package com.ahlawisnu.clippo.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.ahlawisnu.clippo.data.db.AppDatabase
import com.ahlawisnu.clippo.data.repository.ClipboardRepository
import com.ahlawisnu.clippo.util.KeyboardDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Accessibility Service - mendeteksi copy dari sembarang app secara REAL-TIME.
 *
 * Kenapa sebelumnya tidak real-time:
 *  - Hanya bereaksi pada event (event-driven). Kadang event copy tidak terkirim
 *    atau terlewat karena debounce.
 *  - Android 10+: hanya app dengan window visible atau default IME yang boleh
 *    membaca clipboard lewat ClipboardManager.getPrimaryClip(). Foreground Service
 *    biasa TIDAK dianggap foreground untuk keperluan ini.
 *  - AccessibilityService adalah salah satu dari sedikit komponen yang
 *    DIIZINKAN membaca clipboard kapan saja (BackgroundClipboardAccess).
 *
 * Perbaikan v1.4.0:
 *  - Tambah POLLING LOOP internal di AccessibilityService (tiap 700ms).
 *    Karena AccessibilityService selalu boleh baca clipboard, ini membuat
 *    deteksi menjadi REAL-TIME, tidak bergantung pada event copy.
 *  - Event-driven tetap dipertahankan sebagai fast-path (respons < 100ms).
 *  - Dedup berdasarkan content (lastContent) agar tidak spam insert.
 */
class ClipboardAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var repo: ClipboardRepository
    private lateinit var cm: ClipboardManager

    private var lastContent: String? = null
    private var lastEventAt: Long = 0L

    /** Expose setter for companion markSelfWritten. */
    internal fun setLastContentSilently(content: String) {
        lastContent = content
    }
    private var lastKeyboardVisible: Boolean? = null
    private var pollJob: Job? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        repo = ClipboardRepository(AppDatabase.get(this).clipboardDao())
        cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

        serviceInfo = (serviceInfo ?: AccessibilityServiceInfo()).apply {
            eventTypes = AccessibilityEvent.TYPES_ALL_MASK
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            flags = FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
                    AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS or
                    AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
            notificationTimeout = 100
        }
        instance = this

        // Ambil clipboard saat ini sebagai baseline agar tidak menimbulkan duplikat
        lastContent = readClipboardText()

        checkKeyboard()
        startPolling()
        Log.i(TAG, "onServiceConnected; polling started")
    }

    /**
     * Polling internal - ini yang membuat deteksi REAL-TIME.
     *
     * v1.6.0: dipercepat ke 400ms + juga cek keyboard di setiap loop.
     *         Ini memastikan clipboard yang tersalin di app mana pun cepat ter-capture
     *         walaupun event accessibility tidak terkirim.
     */
    private fun startPolling() {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive) {
                try {
                    // 1. Cek clipboard
                    val text = readClipboardText()
                    if (!text.isNullOrBlank() && text != lastContent) {
                        lastContent = text
                        Log.d(TAG, "poll captured: ${text.take(40)}")
                        persistClip(text, "accessibility-poll")
                    }
                    // 2. Cek keyboard (fallback bila event tidak terkirim)
                    checkKeyboard()
                } catch (t: Throwable) {
                    Log.w(TAG, "poll loop error: ${t.message}")
                }
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        // Cek keyboard di semua event window-related — tidak hanya state change.
        // Ini penting karena keyboard bisa muncul di dalam window yang sama.
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            AccessibilityEvent.TYPE_VIEW_FOCUSED -> checkKeyboard()
        }

        if (event.packageName?.toString() == packageName) return

        val now = System.currentTimeMillis()
        if (now - lastEventAt < 120) return
        lastEventAt = now

        val shouldCheck = when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED,
            AccessibilityEvent.TYPE_VIEW_CLICKED,
            AccessibilityEvent.TYPE_VIEW_LONG_CLICKED,
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_VIEW_FOCUSED -> true
            else -> false
        }
        if (!shouldCheck) return

        if (event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            val desc = event.contentDescription?.toString()?.lowercase().orEmpty()
            val text = event.text?.joinToString().orEmpty().lowercase()
            val looksLikeCopy = desc.contains("copy") || desc.contains("salin") ||
                    text.contains("copy") || text.contains("salin")
            if (!looksLikeCopy) return
        }

        val clipText = readClipboardText() ?: return
        if (clipText.isBlank()) return
        if (clipText == lastContent) return
        lastContent = clipText
        Log.d(TAG, "event captured from ${event.packageName}: ${clipText.take(40)}")
        persistClip(clipText, event.packageName?.toString() ?: "unknown")
    }

    /**
     * Deteksi keyboard — v1.6.0 pakai 2 indikator:
     *  1. IME window ada & ukuran > 100px  →  pasti keyboard tampil.
     *  2. Field teks editable sedang fokus  →  kemungkinan besar keyboard juga tampil.
     *
     * Broadcast dikirim hanya saat status BERUBAH (untuk hemat battery).
     */
    private fun checkKeyboard() {
        val imeVisible = KeyboardDetector.isKeyboardVisible(this)
        val focusedEditable = KeyboardDetector.hasFocusedEditableField(this)
        // Gabungan: keyboard dianggap tampil jika IME window muncul ATAU field fokus
        val visible = imeVisible || focusedEditable

        if (lastKeyboardVisible == visible) return
        lastKeyboardVisible = visible
        Log.d(TAG, "keyboard visible=$visible (ime=$imeVisible, focused=$focusedEditable)")

        val intent = Intent(ACTION_KEYBOARD_STATE_CHANGE).apply {
            setPackage(packageName)
            putExtra(EXTRA_KEYBOARD_VISIBLE, visible)
        }
        sendBroadcast(intent)
    }

    private fun readClipboardText(): String? {
        return try {
            val clip = cm.primaryClip ?: return null
            if (clip.itemCount == 0) return null
            clip.getItemAt(0)?.coerceToText(this)?.toString()
        } catch (t: Throwable) {
            Log.w(TAG, "readClipboard failed: ${t.message}")
            null
        }
    }

    private fun persistClip(text: String, sourceApp: String) {
        scope.launch {
            try {
                // Pass `this@ClipboardAccessibilityService` sebagai soundContext:
                // SoundHelper akan bunyi HANYA kalau item benar-benar baru (bukan update anti-duplikat)
                repo.addClip(text, sourceApp, this@ClipboardAccessibilityService)
            } catch (t: Throwable) {
                Log.w(TAG, "repo.addClip failed: ${t.message}")
            }
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        pollJob?.cancel()
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "ClippoA11y"
        private const val POLL_INTERVAL_MS = 400L

        const val ACTION_KEYBOARD_STATE_CHANGE = "com.ahlawisnu.clippo.KEYBOARD_STATE_CHANGE"
        const val EXTRA_KEYBOARD_VISIBLE = "keyboard_visible"

        @Volatile
        private var instance: ClipboardAccessibilityService? = null

        /**
         * Cached node focus terakhir — disimpan SEBELUM user menekan panel floating,
         * karena begitu overlay panel muncul, field focus akan pindah ke overlay kita.
         * Node ini dipakai untuk ACTION_PASTE saat user menekan tombol Tempel.
         */
        @Volatile
        private var cachedFocus: AccessibilityNodeInfo? = null

        /**
         * Konten yang ditulis oleh Clippo sendiri (copy/paste dari floating panel).
         * Polling akan skip konten ini agar tidak ter-insert ulang ke DB
         * (mencegah feedback loop / duplikat).
         */
        @Volatile
        private var selfWritten: String? = null

        /** Dipanggil FloatingService sebelum copyText agar polling tidak capture ulang. */
        fun markSelfWritten(content: String) {
            selfWritten = content
            instance?.setLastContentSilently(content)
        }

        fun isRunning(): Boolean = instance != null

        /** Rekam node focus saat ini — panggil sebelum panel floating di-buka. */
        fun captureFocusedField() {
            val svc = instance ?: return
            cachedFocus = try {
                svc.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                    ?: svc.rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            } catch (t: Throwable) {
                Log.w(TAG, "captureFocusedField failed: ${t.message}")
                null
            }
        }

        /** Bersihkan cache setelah paste. */
        fun clearCachedFocus() {
            cachedFocus = null
        }

        /**
         * Paste ke field yang tadi fokus (sebelum panel dibuka).
         * Pakai cached node kalau ada; fallback ke findFocus biasa.
         */
        fun performPasteOnFocusedField(): Boolean {
            val svc = instance ?: return false
            return try {
                // Utamakan cached focus — field target
                var node: AccessibilityNodeInfo? = cachedFocus
                // Cek apakah masih valid & editable
                if (node == null || !node.isEditable) {
                    node = svc.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                        ?: svc.rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                }
                if (node == null || !node.isEditable) {
                    Log.w(TAG, "performPaste: no editable focused node")
                    return false
                }
                val result = node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
                Log.d(TAG, "performPaste result=$result")
                result
            } catch (t: Throwable) {
                Log.w(TAG, "performPaste failed: ${t.message}")
                false
            } finally {
                cachedFocus = null
            }
        }
    }
}