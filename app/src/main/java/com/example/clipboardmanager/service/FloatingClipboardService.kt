package com.example.clipboardmanager.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.clipboardmanager.data.db.AppDatabase
import com.example.clipboardmanager.data.model.ClipboardItem
import com.example.clipboardmanager.util.ClipboardHelper
import com.example.clipboardmanager.util.timeAgo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Floating window berisi daftar clipboard.
 * - Tap item -> paste (copy ke clipboard, tutup)
 */
class FloatingClipboardService : Service(), LifecycleOwner, SavedStateRegistryOwner {

    private lateinit var windowManager: WindowManager
    private var floatingView: View? = null
    private lateinit var lifecycleRegistry: LifecycleRegistry
    private lateinit var savedStateRegistryController: SavedStateRegistryController

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    private val itemsState = mutableStateListOf<ClipboardItem>()

    override fun onCreate() {
        super.onCreate()
        lifecycleRegistry = LifecycleRegistry(this)
        savedStateRegistryController = SavedStateRegistryController.create(this)
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED

        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        startForeground(1002, buildNotification())
        addFloatingView()
        observeClipboard()
    }

    private fun observeClipboard() {
        val dao = AppDatabase.get(this).clipboardDao()
        scope.launch {
            dao.observeAll().collectLatest { list ->
                itemsState.clear()
                itemsState.addAll(list)
            }
        }
    }

    private fun addFloatingView() {
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            (resources.displayMetrics.heightPixels * 0.45).toInt(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM
            y = 40
        }

        val composeView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@FloatingClipboardService)
            setViewTreeSavedStateRegistryOwner(this@FloatingClipboardService)
            setContent {
                MaterialTheme {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        tonalElevation = 4.dp,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        FloatingContent(
                            items = itemsState,
                            onPaste = { item ->
                                ClipboardHelper.copyText(
                                    this@FloatingClipboardService, item.content
                                )
                                stopSelf()
                            },
                            onClose = { stopSelf() }
                        )
                    }
                }
            }
        }
        floatingView = composeView
        windowManager.addView(composeView, params)
    }

    @Composable
    private fun FloatingContent(
        items: List<ClipboardItem>,
        onPaste: (ClipboardItem) -> Unit,
        onClose: () -> Unit
    ) {
        Column(Modifier.padding(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Clipboard", style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, null)
                }
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(items) { item ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        onClick = { onPaste(item) }
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(
                                item.content.take(60) +
                                    if (item.content.length > 60) "\u2026" else "",
                                maxLines = 2,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Row(Modifier.padding(top = 4.dp)) {
                                Text(
                                    timeAgo(item.timestamp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (item.pinned) Text("  \uD83D\uDCCC")
                                if (item.locked) Text("  \uD83D\uDD12")
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        floatingView?.let { windowManager.removeView(it) }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification(): Notification {
        val channelId = "floating_clipboard"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                channelId, "Floating Clipboard", NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("Floating Clipboard")
            .setSmallIcon(android.R.drawable.ic_menu_edit)
            .setOngoing(true)
            .build()
    }
}