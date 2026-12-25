package com.example.clipboardmanager.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.clipboardmanager.data.model.ClipboardItem

/**
 * Dialog untuk merge beberapa item terpilih.
 * User bisa memilih separator (newline, spasi, koma).
 */
@Composable
fun MergeDialog(
    selected: List<ClipboardItem>,
    onDismiss: () -> Unit,
    onConfirm: (separator: String) -> Unit
) {
    var separator by remember { mutableStateOf("\n") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Merge ${selected.size} clipboard") },
        text = {
            Column {
                Text("Preview:", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(8.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        selected.joinToString(separator) { it.content.take(30) },
                        modifier = Modifier.padding(8.dp),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text("Separator:", style = MaterialTheme.typography.labelMedium)
                Row(Modifier.padding(top = 8.dp)) {
                    listOf("\n" to "Newline", " " to "Space", ", " to "Comma")
                        .forEach { (sep, label) ->
                            FilterChip(
                                selected = separator == sep,
                                onClick = { separator = sep },
                                label = { Text(label) },
                                modifier = Modifier.padding(end = 6.dp)
                            )
                        }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(separator) }) { Text("Merge") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}