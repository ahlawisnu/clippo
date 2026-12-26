package com.ahlawisnu.clippo.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ahlawisnu.clippo.data.model.ClipboardItem
import com.ahlawisnu.clippo.util.ClipboardHelper
import com.ahlawisnu.clippo.util.timeAgo

/**
 * Satu kartu clipboard.
 * - Tap biasa       -> copy konten ke clipboard
 * - Long-press      -> masuk mode selection (untuk merge / delete massal)
 * - Tap saat select -> toggle check
 * - Tombol Delete   -> hapus item (locked tidak bernarf kuning -> tetap tampil tapi tidak bisa dihapus)
 * - isNewest=true   -> highlight clip paling baru
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ClipboardCard(
    item: ClipboardItem,
    selected: Boolean,
    selectionMode: Boolean,
    isNewest: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleLock: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val ctx = LocalContext.current

    // Warna container:
    // selected (dipilih) > newest (terbaru highlight) > pinned > default
    val containerColor = when {
        selected -> MaterialTheme.colorScheme.primaryContainer
        isNewest -> MaterialTheme.colorScheme.tertiaryContainer
        item.pinned -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .then(
                // Border aksen untuk item terbaru (extra visual cue)
                if (isNewest && !selected) {
                    Modifier.border(
                        width = 1.5.dp,
                        color = MaterialTheme.colorScheme.tertiary,
                        shape = MaterialTheme.shapes.medium
                    )
                } else Modifier
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Row(
            Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selectionMode) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = { onClick() },
                    enabled = !item.locked || selected
                )
                Spacer(Modifier.width(8.dp))
            }

            Column(Modifier.weight(1f)) {
                if (isNewest) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "TERBARU",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                }
                Text(
                    text = item.content,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = timeAgo(item.timestamp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (item.sourceApp != "unknown") {
                        Text(
                            "  \u2022  ${item.sourceApp}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (item.pinned) Text("  \uD83D\uDCCC")
                    if (item.locked) Text("  \uD83D\uDD12")
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Row {
                    IconButton(onClick = onTogglePin) {
                        Icon(
                            if (item.pinned) Icons.Filled.PushPin
                            else Icons.Outlined.PushPin,
                            contentDescription = "Pin",
                            tint = if (item.pinned) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onEdit) {
                        Icon(
                            Icons.Filled.Edit,
                            contentDescription = "Edit",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row {
                    // Copy content (bukan toggle lock) — terpisah dari Lock button
                    IconButton(
                        onClick = { ClipboardHelper.copyText(ctx, item.content) }
                    ) {
                        Icon(
                            Icons.Filled.ContentCopy,
                            contentDescription = "Salin",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    // Lock toggle — terpisah, selalu bisa toggle
                    IconButton(onClick = onToggleLock) {
                        Icon(
                            if (item.locked) Icons.Filled.Lock else Icons.Outlined.Lock,
                            contentDescription = if (item.locked) "Buka kunci" else "Kunci",
                            tint = if (item.locked) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        enabled = !item.locked
                    ) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = "Hapus",
                            tint = if (item.locked) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            else MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}