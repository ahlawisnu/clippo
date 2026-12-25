package com.example.clipboardmanager.data.repository

import com.example.clipboardmanager.data.db.ClipboardDao
import com.example.clipboardmanager.data.model.ClipboardItem
import kotlinx.coroutines.flow.Flow

class ClipboardRepository(private val dao: ClipboardDao) {

    fun observeAll(): Flow<List<ClipboardItem>> = dao.observeAll()

    /**
     * Simpan clip baru dengan anti-duplikat:
     * jika konten sama sudah ada -> perbarui timestamp saja.
     */
    suspend fun addClip(content: String, sourceApp: String = "unknown"): Boolean {
        if (content.isBlank()) return false
        val existing = dao.findByContent(content)
        return if (existing != null) {
            dao.update(existing.copy(timestamp = System.currentTimeMillis()))
            false
        } else {
            dao.insert(ClipboardItem(content = content, sourceApp = sourceApp))
            true
        }
    }

    suspend fun addRemote(item: ClipboardItem) {
        if (dao.findByContent(item.content) == null) dao.insert(item)
    }

    suspend fun getUnlocked(): List<ClipboardItem> = dao.getAllUnlocked()

    suspend fun togglePin(item: ClipboardItem) = dao.update(item.copy(pinned = !item.pinned))
    suspend fun toggleLock(item: ClipboardItem) = dao.update(item.copy(locked = !item.locked))

    suspend fun delete(item: ClipboardItem) {
        if (!item.locked) dao.delete(item)
    }

    suspend fun clearUnlocked() = dao.deleteAllUnlocked()

    /**
     * Merge beberapa item menjadi satu clip gabungan.
     * Item asli tetap ada; hasil merge disimpan sebagai item baru.
     */
    suspend fun merge(items: List<ClipboardItem>, separator: String = "\n"): ClipboardItem {
        val merged = items.joinToString(separator) { it.content }
        val newItem = ClipboardItem(
            content = merged,
            sourceApp = "merge",
            mergedFrom = items.joinToString(",") { it.id }
        )
        dao.insert(newItem)
        return newItem
    }
}