package com.ahlawisnu.clippo.util

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log

/**
 * Helper untuk bunyi notifikasi saat konten benar-benar tersimpan di clipboard.
 *
 * Menggunakan ToneGenerator sehingga tidak perlu resource audio — ringan, langsung bunyi.
 * Juga ada vibrate kecil sebagai feedback taktil (opsional).
 */
object SoundHelper {

    private const val TAG = "ClippoSound"

    @Volatile
    private var toneGen: ToneGenerator? = null

    /** Bunyikan nada pendek saat clipboard berhasil disimpan. */
    fun playSaved(context: Context) {
        try {
            val tg = toneGen ?: ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80).also {
                toneGen = it
            }
            tg.startTone(ToneGenerator.TONE_PROP_ACK, 120)
        } catch (t: Throwable) {
            Log.w(TAG, "playSaved failed: ${t.message}")
            // Recreate next time
            toneGen = null
        }
        vibrateShort(context)
    }

    private fun vibrateShort(context: Context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE)
                        as? VibratorManager
                val vib = vm?.defaultVibrator ?: return
                vib.vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val vib = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                        ?: return
                vib.vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        } catch (t: Throwable) {
            Log.w(TAG, "vibrateShort failed: ${t.message}")
        }
    }

    /** Release tone generator ketika service dihentikan. */
    fun release() {
        try {
            toneGen?.release()
        } catch (_: Throwable) {}
        toneGen = null
    }
}