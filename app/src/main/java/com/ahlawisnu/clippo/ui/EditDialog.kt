package com.ahlawisnu.clippo.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ahlawisnu.clippo.data.model.ClipboardItem

/**
 * Dialog edit konten clipboard.
 * Bisa multi-baris (semua clipboard teks didukung).
 */
@Composable
fun EditDialog(
    item: ClipboardItem,
    onDismiss: () -> Unit,
    onConfirm: (newContent: String) -> Unit
) {
    var value by remember(item.id) { mutableStateOf(item.content) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit clipboard") },
        text = {
            Column {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp),
                    label = { Text("Konten") },
                    maxLines = 12
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(value) },
                enabled = value.isNotBlank()
            ) { Text("Simpan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}