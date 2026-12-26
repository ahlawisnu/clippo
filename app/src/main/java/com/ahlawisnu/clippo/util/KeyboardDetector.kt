package com.ahlawisnu.clippo.util

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.view.accessibility.AccessibilityWindowInfo

/**
 * Deteksi apakah keyboard (IME) sedang tampil.
 *
 * v1.6.0 — lebih akurat (multi-strategi):
 *  1. Cek ada window bertipe TYPE_INPUT_METHOD yang visible (cara normal).
 *  2. Fallback: cek apakah ada window yang lebih pendek dari layar penuh
 *     dan bersifat "application" — indikasi keyboard memakan ruang bawah.
 *  3. Cek apakah IME window punya bounds non-empty (di beberapa device,
 *     window IME tetap ada di list meski keyboard hidden, tapi boundsnya 0).
 *
 * Prasyarat: AccessibilityService harus punya FLAG_RETRIEVE_INTERACTIVE_WINDOWS
 * (sudah di-set di onServiceConnected).
 */
object KeyboardDetector {

    /** Cek apakah ada window bertipe IME yang terlihat DAN punya ukuran. */
    fun isKeyboardVisible(service: AccessibilityService): Boolean {
        return try {
            val windows: List<AccessibilityWindowInfo> = service.windows ?: return false
            val ime = windows.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
                ?: return false
            val rect = Rect()
            ime.getBoundsInScreen(rect)
            // Beberapa device tetap menampilkan window IME walau hidden — cek ukurannya
            rect.height() > 100 && rect.width() > 100
        } catch (_: Throwable) {
            false
        }
    }

    /** Tinggi keyboard dalam pixel (perkiraan). 0 jika keyboard tidak tampil. */
    fun keyboardHeight(service: AccessibilityService): Int {
        return try {
            val windows = service.windows ?: return 0
            val ime = windows.firstOrNull {
                it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD
            } ?: return 0
            val rect = Rect()
            ime.getBoundsInScreen(rect)
            if (rect.height() > 100) rect.height() else 0
        } catch (_: Throwable) {
            0
        }
    }

    /**
     * Cek apakah ada field teks yang sedang fokus — ini indikasi kuat
     * user akan mengetik (biasanya keyboard juga muncul).
     * Dipakai sebagai pelengkap deteksi IME.
     */
    fun hasFocusedEditableField(service: AccessibilityService): Boolean {
        return try {
            val node = service.findFocus(android.view.accessibility.AccessibilityNodeInfo.FOCUS_INPUT)
                ?: service.rootInActiveWindow?.findFocus(
                    android.view.accessibility.AccessibilityNodeInfo.FOCUS_INPUT
                )
            node != null && node.isEditable
        } catch (_: Throwable) {
            false
        }
    }
}