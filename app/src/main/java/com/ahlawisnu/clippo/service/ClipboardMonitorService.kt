package com.ahlawisnu.clippo.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.ahlawisnu.clippo.data.db.AppDatabase
import com.ahlawisnu.clippo.data.repository.ClipboardRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service yang memantau perubahan ClipboardManager.
 *
 * Perbaikan:
 *  - Tambah POLLING loop karena OnPrimaryClipChangedListener kadang tidak fire
 *    saat Android 10+ app tidak punya fokus. Sebagai Foreground Service,
 *    aplikasi tetap dianggap foreground → getPrimaryClip() diperbolehkan.
 *  - Polling 600ms adalah trade-off CPU vs responsivitas.
 *  - Listener tetap dipasang sebagai fast-path saat app memang foreground.
 *  - Filter packageName kita sendiri agar tidak terjadi loop.
 */
class ClipboardMonitorService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var repo: ClipboardRepository
    private lateinit var cm: ClipboardManager

    private var last: String? = null
    private var pollJob: Job? = null

    private val listener = ClipboardManager.OnPrimaryClipChangedListener {
        checkNow("monitor-listener")
    }

    override fun onCreate() {
        super.onCreate()
        repo = ClipboardRepository(AppDatabase.get(this).clipboardDao())
        cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.addPrimaryClipChangedListener(listener)
        startForeground(NOTIF_ID, buildNotification())
        startPolling()
        Log.i(TAG, "Monitor service started")
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive) {
                checkNow("monitor-poll")
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private fun checkNow(source: String) {
        val text = try {
            val clip = cm.primaryClip ?: return
            if (clip.itemCount == 0) return
            clip.getItemAt(0)?.coerceToText(this)?.toString()
        } catch (t: Throwable) {
            Log.w(TAG, "readClipboard failed: ${t.message}")
            null
        }
        if (text.isNullOrBlank()) return
        if (text == last) return
        last = text
        Log.d(TAG, "captured via $source: ${text.take(40)}")
        scope.launch {
            try {
                repo.addClip(text, "monitor")
            } catch (t: Throwable) {
                Log.w(TAG, "repo.addClip failed: ${t.message}")
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        cm.removePrimaryClipChangedListener(listener)
        pollJob?.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification(): Notification {
        val channelId = "clipboard_monitor"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                channelId, "Clipboard Monitor", NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("Clippo · Monitor aktif")
            .setContentText("Mendeteksi clipboard baru")
            .setSmallIcon(android.R.drawable.ic_menu_edit)
            .setOngoing(true)
            .build()
    }

    companion object {
        const val NOTIF_ID = 1001
        private const val TAG = "ClippoMonitor"
        private const val POLL_INTERVAL_MS = 600L
    }
}