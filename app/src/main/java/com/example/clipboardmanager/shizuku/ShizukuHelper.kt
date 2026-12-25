package com.example.clipboardmanager.shizuku

import android.content.Context
import rikka.shizuku.Shizuku

/**
 * Helper Shizuku untuk operasi system-level.
 * Dipakai sebagai fallback clipboard access pada Android 10+.
 */
object ShizukuHelper {

    const val PERMISSION_REQUEST_CODE = 1001

    fun isAvailable(): Boolean = try {
        Shizuku.pingBinder()
    } catch (_: Throwable) { false }

    fun isGranted(): Boolean = isAvailable() && try {
        Shizuku.checkSelfPermission() == 0
    } catch (_: Throwable) { false }

    fun requestPermission() {
        if (isAvailable() && !isGranted()) {
            try {
                Shizuku.requestPermission(PERMISSION_REQUEST_CODE)
            } catch (_: Throwable) { }
        }
    }

    fun runWithShizuku(fallback: () -> Unit, block: () -> Unit) {
        try {
            if (isGranted()) block() else fallback()
        } catch (_: Throwable) { fallback() }
    }

    fun logClipboardWrite(context: Context, content: String) {
        // Titik ekstensi untuk hook API Shizuku di masa depan.
    }
}