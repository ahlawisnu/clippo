package com.ahlawisnu.clippo.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.ahlawisnu.clippo.data.db.AppDatabase
import com.ahlawisnu.clippo.data.repository.ClipboardRepository
import com.ahlawisnu.clippo.util.KeyboardDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Accessibility Service - mendeteksi copy dari sembarang app,
 * plus deteksi keyboard muncul/hilang untuk auto-show floating bubble,
 * dan eksekusi ACTION_PASTE untuk fitur tombol Tempel.
 */
class ClipboardAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var repo: ClipboardRepository
    private lateinit var cm: ClipboardManager

    private var lastContent: String? = null
    private var lastEventAt: Long = 0L
    private var lastKeyboardVisible: Boolean? = null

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

        // Cek awal keyboard
        checkKeyboard()
        Log.i(TAG, "onServiceConnected; can retrieve clipboard")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        // Deteksi keyboard pada event window state change (paling relevan)
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            checkKeyboard()
        }

        // Skip event dari package sendiri
        if (event.packageName?.toString() == packageName) return

        // Debounce ketat
        val now = System.currentTimeMillis()
        if (now - lastEventAt < 120) return
        lastEventAt = now

        val shouldCheck = when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED,
            AccessibilityEvent.TYPE_VIEW_CLICKED,
            AccessibilityEvent.TYPE_VIEW_LONG_CLICKED,
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> true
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

        readClipboardSafely(event.packageName?.toString() ?: "unknown")
    }

    private fun checkKeyboard() {
        val visible = KeyboardDetector.isKeyboardVisible(this)
        if (lastKeyboardVisible == visible) return
        lastKeyboardVisible = visible
        Log.d(TAG, "keyboard visible=$visible")

        val intent = Intent(ACTION_KEYBOARD_STATE_CHANGE).apply {
            setPackage(packageName)
            putExtra(EXTRA_KEYBOARD_VISIBLE, visible)
        }
        sendBroadcast(intent)
    }

    private fun readClipboardSafely(sourcePackage: String) {
        val text = try {
            val clip = cm.primaryClip ?: return
            if (clip.itemCount == 0) return
            val item = clip.getItemAt(0)
            item.coerceToText(this)?.toString()
        } catch (t: Throwable) {
            Log.w(TAG, "readClipboard failed: ${t.message}")
            null
        }

        if (text.isNullOrBlank()) return
        if (text == lastContent) return

        lastContent = text
        Log.d(TAG, "captured from $sourcePackage: ${text.take(40)}")
        scope.launch {
            try {
                repo.addClip(text, sourcePackage)
            } catch (t: Throwable) {
                Log.w(TAG, "repo.addClip failed: ${t.message}")
            }
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "ClippoA11y"

        const val ACTION_KEYBOARD_STATE_CHANGE = "com.ahlawisnu.clippo.KEYBOARD_STATE_CHANGE"
        const val EXTRA_KEYBOARD_VISIBLE = "keyboard_visible"

        /** Referensi ke instance aktif agar bisa dipanggil dari luar (mis. FloatingService). */
        @Volatile
        private var instance: ClipboardAccessibilityService? = null

        fun isRunning(): Boolean = instance != null

        /**
         * Lakukan ACTION_PASTE pada field yang sedang fokus.
         * Dipakai oleh tombol "Tempel" di floating clipboard.
         *
         * @return true jika paste berhasil dijalankan.
         */
        fun performPasteOnFocusedField(): Boolean {
            val svc = instance ?: return false
            return try {
                val node = svc.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                    ?: svc.rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                    ?: return false
                if (!node.isEditable) return false
                node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
            } catch (t: Throwable) {
                Log.w(TAG, "performPaste failed: ${t.message}")
                false
            }
        }
    }
}