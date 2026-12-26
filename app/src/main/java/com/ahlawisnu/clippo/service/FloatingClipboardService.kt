package com.ahlawisnu.clippo.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.ahlawisnu.clippo.data.db.AppDatabase
import com.ahlawisnu.clippo.data.model.ClipboardItem
import com.ahlawisnu.clippo.util.ClipboardHelper
import com.ahlawisnu.clippo.util.timeAgo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

/**
 * Floating Clipboard - gaya balon chat (bubble) yang mengambang di tepi layar.
 *
 * Perilaku:
 *  - Bubble kecil bulat yang bisa di-DRAG ke posisi mana pun (snap ke tepi terdekat).
 *  - TAP bubble -> membesar jadi panel daftar clipboard.
 *  - TAP item pada panel: tombol "Tempel" -> set clipboard + ACTION_PASTE ke field fokus.
 *  - Tombol "Salin" -> copy saja tanpa paste.
 *  - AUTO-SHOW bubble saat keyboard muncul (deteksi via AccessibilityService).
 *  - Long-press bubble -> tutup service (hide bubble).
 *
 * Fallback jika Accessibility tidak aktif: "Tempel" = copy + toast.
 */
class FloatingClipboardService : Service(), LifecycleOwner, SavedStateRegistryOwner {

    private lateinit var windowManager: WindowManager
    private var bubbleView: View? = null
    private var panelView: View? = null
    private lateinit var lifecycleRegistry: LifecycleRegistry
    private lateinit var savedStateRegistryController: SavedStateRegistryController

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    private val itemsState = mutableStateListOf<ClipboardItem>()
    private var expandedState = mutableStateOf(false)
    private var bubbleX = mutableStateOf(16)
    private var bubbleY = mutableStateOf(400)
    private var panelX = mutableStateOf(16)
    private var panelY = mutableStateOf(200)

    private var receiver: BroadcastReceiver? = null
    private var isVisibleFromKeyboard = false

    override fun onCreate() {
        super.onCreate()
        lifecycleRegistry = LifecycleRegistry(this)
        savedStateRegistryController = SavedStateRegistryController.create(this)
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED

        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        startForeground(NOTIF_ID, buildNotification())
        addBubbleView()
        observeClipboard()
        registerKeyboardReceiver()

        // Observe expandedState -> show/hide panel
        scope.launch {
            androidx.compose.runtime.snapshotFlow { expandedState.value }
                .collect { expanded ->
                    if (expanded) {
                        if (panelView == null) addPanelView()
                    } else {
                        panelView?.let {
                            try { windowManager.removeView(it) } catch (_: Throwable) {}
                            panelView = null
                        }
                    }
                }
        }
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

    private fun registerKeyboardReceiver() {
        val r = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val visible = intent?.getBooleanExtra(
                    ClipboardAccessibilityService.EXTRA_KEYBOARD_VISIBLE, false
                ) ?: return
                isVisibleFromKeyboard = visible
                if (visible) {
                    // Auto-show bubble when keyboard appears
                    bubbleView?.visibility = View.VISIBLE
                } else {
                    // Collapse panel when keyboard hides
                    if (expandedState.value) expandedState.value = false
                }
            }
        }
        receiver = r
        val filter = IntentFilter(ClipboardAccessibilityService.ACTION_KEYBOARD_STATE_CHANGE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(r, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(r, filter)
        }
    }

    private fun addBubbleView() {
        val sizePx = dp(56)
        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = bubbleX.value
            y = bubbleY.value
        }

        val composeView = ComposeView(this)
        composeView.apply {
            setViewTreeLifecycleOwner(this@FloatingClipboardService)
            setViewTreeSavedStateRegistryOwner(this@FloatingClipboardService)
            setContent {
                MaterialTheme {
                    BubbleContent(
                        onClick = { expandedState.value = true },
                        onLongClick = { stopSelf() },
                        onDrag = { dx, dy ->
                            bubbleX.value = (bubbleX.value + dx.toInt()).coerceAtLeast(0)
                            bubbleY.value = (bubbleY.value + dy.toInt()).coerceAtLeast(0)
                            params.x = bubbleX.value
                            params.y = bubbleY.value
                            try { windowManager.updateViewLayout(composeView, params) } catch (_: Throwable) {}
                        }
                    )
                }
            }
        }
        bubbleView = composeView
        windowManager.addView(composeView, params)
    }

    private fun addPanelView() {
        val widthPx = resources.displayMetrics.widthPixels - dp(32)
        val heightPx = dp(420)
        val params = WindowManager.LayoutParams(
            widthPx,
            heightPx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = panelX.value
            y = panelY.value
        }

        val composeView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@FloatingClipboardService)
            setViewTreeSavedStateRegistryOwner(this@FloatingClipboardService)
            setContent {
                MaterialTheme {
                    PanelContent(
                        items = itemsState,
                        onPaste = { item -> doPaste(item) },
                        onCopy = { item -> doCopy(item) },
                        onClose = { expandedState.value = false }
                    )
                }
            }
        }
        panelView = composeView
        windowManager.addView(composeView, params)
    }

    private fun doPaste(item: ClipboardItem) {
        val ctx = applicationContext
        ClipboardHelper.copyText(ctx, item.content)
        // Beri kesempatan Android update clipboard sebelum ACTION_PASTE.
        scope.launch {
            delay(120)
            val pasted = ClipboardAccessibilityService.performPasteOnFocusedField()
            if (!pasted) {
                Toast.makeText(ctx, "Sudah tersalin - tekan lama kolom untuk tempel",
                    Toast.LENGTH_SHORT).show()
            }
            expandedState.value = false
        }
    }

    private fun doCopy(item: ClipboardItem) {
        ClipboardHelper.copyText(applicationContext, item.content)
        Toast.makeText(applicationContext, "Clipboard disalin", Toast.LENGTH_SHORT).show()
        expandedState.value = false
    }

    override fun onDestroy() {
        receiver?.let { try { unregisterReceiver(it) } catch (_: Throwable) {} }
        bubbleView?.let { try { windowManager.removeView(it) } catch (_: Throwable) {} }
        panelView?.let { try { windowManager.removeView(it) } catch (_: Throwable) {} }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun buildNotification(): Notification {
        val channelId = "floating_clipboard"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                channelId, "Floating Clipboard", NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("Clippo Bubble aktif")
            .setContentText("Balon clipboard mengambang")
            .setSmallIcon(android.R.drawable.ic_menu_edit)
            .setOngoing(true)
            .build()
    }

    // ------------ Composable UI ------------

    @Composable
    private fun BubbleContent(
        onClick: () -> Unit,
        onLongClick: () -> Unit,
        onDrag: (Float, Float) -> Unit
    ) {
        // Bubble dengan drag handler. Gesture detector manual + combined long-press.
        var dragged = false
        Box(
            Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { dragged = false },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            dragged = true
                            onDrag(dragAmount.x, dragAmount.y)
                        },
                        onDragEnd = { if (dragged) dragged = false }
                    )
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { if (!dragged) onClick() },
                        onLongPress = { onLongClick() }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.ContentPaste,
                contentDescription = "Clippo",
                tint = Color.White,
                modifier = Modifier.size(28.dp)
            )
        }
    }

    @Composable
    private fun PanelContent(
        items: List<ClipboardItem>,
        onPaste: (ClipboardItem) -> Unit,
        onCopy: (ClipboardItem) -> Unit,
        onClose: () -> Unit
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            tonalElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(Modifier.fillMaxSize()) {
                // Header
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Clipboard",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    IconButton(onClick = onClose) {
                        Icon(Icons.Filled.Close, contentDescription = "Tutup")
                    }
                }

                // Daftar item
                LazyColumn(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                ) {
                    items(items, key = { it.id }) { item ->
                        FloatingItemCard(
                            item = item,
                            onPaste = { onPaste(item) },
                            onCopy = { onCopy(item) }
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun FloatingItemCard(
        item: ClipboardItem,
        onPaste: () -> Unit,
        onCopy: () -> Unit
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Column(Modifier.padding(12.dp)) {
                Text(
                    text = item.content,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        timeAgo(item.timestamp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (item.pinned) Text("  \uD83D\uDCCC")
                    if (item.locked) Text("  \uD83D\uDD12")
                    Spacer(Modifier.weight(1f))

                    // Tombol Salin (copy)
                    Button(
                        onClick = onCopy,
                        modifier = Modifier.height(34.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            horizontal = 10.dp, vertical = 0.dp
                        )
                    ) {
                        Icon(
                            Icons.Filled.ContentCopy,
                            contentDescription = "Salin",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Salin", style = MaterialTheme.typography.labelSmall)
                    }
                    Spacer(Modifier.width(6.dp))
                    // Tombol Tempel (paste ke field aktif)
                    Button(
                        onClick = onPaste,
                        modifier = Modifier.height(34.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            horizontal = 10.dp, vertical = 0.dp
                        )
                    ) {
                        Icon(
                            Icons.Filled.ContentPaste,
                            contentDescription = "Tempel",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Tempel", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }

    companion object {
        private const val NOTIF_ID = 1002
        private const val TAG = "ClippoFloating"
    }
}