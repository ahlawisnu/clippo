package com.example.clipboardmanager.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "clipboard_items")
data class ClipboardItem(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val pinned: Boolean = false,
    val locked: Boolean = false,
    val sourceApp: String = "unknown",
    val mergedFrom: String? = null,
    val syncedFrom: String? = null
)