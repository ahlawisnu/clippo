package com.ahlawisnu.clippo.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.ahlawisnu.clippo.data.db.AppDatabase
import com.ahlawisnu.clippo.data.repository.ClipboardRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Accessibility Service - mendeteksi copy dari sembarang app.
 *
 * Kenapa versi lama tidak bekerja:
 *  1. Event TYPE_WINDOW_CONTENT_CHANGED terlalu sering dan tidak sinkron dengan copy.
 *  2. Android 10+ membatasi ClipboardManager.getPrimaryClip() di background.
 *     Namun AccessibilityService diperbolehkan membaca clipboard (BackgroundClipboardAccess),
 *     asalkan app yang punya service ini tetap dianggap "kompatibel background clipboard".
 *
 * Perbaikan pada versi ini:
 *  - Listen ke semua event relevan: TYPE_VIEW_TEXT_SELECTION_CHANGED,
 *    TYPE_VIEW_CLICKED (deteksi tombol Copy), TYPE_WINDOW_CONTENT_CHANGED (fallback).
 *  - Debounce 150ms supaya tidak spam query clipboard.
 *  - Filter event dari package kita sendiri (hindari loop saat kita menulis clipboard).
 *  - Log agar mudah debug di logcat (`adb logcat -s ClippoA11y`).
 */
class ClipboardAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var repo: ClipboardRepository
    private lateinit var cm: ClipboardManager

    private var lastContent: String? = null
    private var lastEventAt: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        repo = ClipboardRepository(AppDatabase.get(this).clipboardDao())
        cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

        // Tambahkan flag agar kita menerima semua text selection event & bisa retrieve content.
        serviceInfo = (serviceInfo ?: AccessibilityServiceInfo()).apply {
            eventTypes = AccessibilityEvent.TYPES_ALL_MASK
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            flags = AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
                    AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS or
                    AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
            notificationTimeout = 100
        }
        Log.i(TAG, "onServiceConnected; can retrieve clipboard")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.packageName?.toString() == packageName) return

        // Debounce ketat - jika baru < 120ms lalu sudah check, skip.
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

        // Untuk click events, kita hanya baca clipboard kalau tombol copy biasanya memicu
        // content description yang mengandung "copy"/"salin" (heuristik umum).
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            val desc = event.contentDescription?.toString()?.lowercase().orEmpty()
            val text = event.text?.joinToString().orEmpty().lowercase()
            val looksLikeCopy = desc.contains("copy") || desc.contains("salin") ||
                    text.contains("copy") || text.contains("salin")
            if (!looksLikeCopy) return
        }

        readClipboardSafely(event.packageName?.toString() ?: "unknown")
    }

    private fun readClipboardSafely(sourcePackage: String) {
        val text = try {
            val clip = cm.primaryClip ?: return
            if (clip.itemCount == 0) return
            val item = clip.getItemAt(0)
            // Uji benar-benar teks yang valid (bukan URI / intent).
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

    companion object {
        private const val TAG = "ClippoA11y"
    }
}