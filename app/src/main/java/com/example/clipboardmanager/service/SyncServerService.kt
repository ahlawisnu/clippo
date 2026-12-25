package com.example.clipboardmanager.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.clipboardmanager.data.db.AppDatabase
import com.example.clipboardmanager.data.model.ClipboardItem
import com.example.clipboardmanager.data.repository.ClipboardRepository
import com.google.gson.Gson
import fi.iki.elonen.NanoHTTPD
import kotlinx.coroutines.runBlocking

/**
 * Server HTTP ringan di port 8765.
 * Endpoint:
 *   GET  /list              -> JSON daftar clip terbaru (unlocked)
 *   POST /push (JSON item)  -> tambahkan clip dari perangkat lain
 */
class SyncServerService : Service() {

    private var server: SyncHttpServer? = null
    private lateinit var repo: ClipboardRepository

    companion object { const val PORT = 8765 }

    override fun onCreate() {
        super.onCreate()
        repo = ClipboardRepository(AppDatabase.get(this).clipboardDao())
        startForeground(1003, buildNotification())
        server = SyncHttpServer(repo, PORT).also { it.start() }
    }

    override fun onDestroy() {
        server?.stop()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification(): Notification {
        val id = "sync_server"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                id, "Sync Server", NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
        return NotificationCompat.Builder(this, id)
            .setContentTitle("Sync Server aktif :${PORT}")
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setOngoing(true)
            .build()
    }
}

class SyncHttpServer(
    private val repo: ClipboardRepository,
    port: Int
) : NanoHTTPD(port) {

    private val gson = Gson()

    override fun serve(session: IHTTPSession): Response {
        return when {
            session.uri == "/list" && session.method == Method.GET -> {
                val items = runBlocking { repo.getUnlocked() }
                jsonResponse(gson.toJson(items))
            }
            session.uri == "/push" && session.method == Method.POST -> {
                val body = HashMap<String, String>()
                session.parseBody(body)
                val payload = body["postData"] ?: ""
                val item = gson.fromJson(payload, ClipboardItem::class.java)
                if (item != null && item.content.isNotBlank()) {
                    runBlocking { repo.addRemote(item) }
                    newFixedLengthResponse("OK")
                } else {
                    newFixedLengthResponse(Response.Status.BAD_REQUEST, "text/plain", "bad")
                }
            }
            else -> newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "404")
        }
    }

    private fun jsonResponse(json: String): Response =
        newFixedLengthResponse(Response.Status.OK, "application/json", json)
}