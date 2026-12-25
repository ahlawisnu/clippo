package com.example.clipboardmanager.service

import android.accessibilityservice.AccessibilityService
import android.content.ClipboardManager
import android.content.Context
import android.view.accessibility.AccessibilityEvent
import com.example.clipboardmanager.data.db.AppDatabase
import com.example.clipboardmanager.data.repository.ClipboardRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Accessibility Service - mendeteksi copy dari sembarang app.
 */
class ClipboardAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var lastContent: String? = null
    private lateinit var repo: ClipboardRepository

    override fun onServiceConnected() {
        repo = ClipboardRepository(AppDatabase.get(this).clipboardDao())
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val text = try {
                    cm.primaryClip?.takeIf { it.itemCount > 0 }
                        ?.getItemAt(0)?.coerceToText(this)?.toString()
                } catch (_: Throwable) { null }

                if (!text.isNullOrBlank() && text != lastContent) {
                    lastContent = text
                    scope.launch {
                        repo.addClip(text, event.packageName?.toString() ?: "unknown")
                    }
                }
            }
        }
    }

    override fun onInterrupt() {}
}