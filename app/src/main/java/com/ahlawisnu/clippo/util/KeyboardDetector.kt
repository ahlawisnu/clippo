package com.ahlawisnu.clippo.util

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.view.accessibility.AccessibilityWindowInfo

/**
 * Deteksi apakah keyboard (IME) sedang tampil dengan memeriksa jendela
 * interaktif lewat AccessibilityService.
 *
 * Kenapa pakai Accessibility bukan WindowInsets:
 *  - Overlay service (TYPE_APPLICATION_OVERLAY) tidak punya WindowInsets dari app lain.
 *  - AccessibilityService bisa enqueue daftar window global, salah satunya IME.
 */
object KeyboardDetector {

    /** Cek apakah ada window bertipe IME yang terlihat. */
    fun isKeyboardVisible(service: AccessibilityService): Boolean {
        return try {
            val windows: List<AccessibilityWindowInfo> =
                service.windows ?: return false
            windows.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Tinggi keyboard dalam pixel (perkiraan), berdasarkan bounds window IME.
     * Jika keyboard tidak tampil, return 0.
     */
    fun keyboardHeight(service: AccessibilityService): Int {
        return try {
            val windows = service.windows ?: return 0
            val ime = windows.firstOrNull {
                it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD
            } ?: return 0
            val rect = Rect()
            ime.getBoundsInScreen(rect)
            rect.height()
        } catch (_: Throwable) {
            0
        }
    }
}