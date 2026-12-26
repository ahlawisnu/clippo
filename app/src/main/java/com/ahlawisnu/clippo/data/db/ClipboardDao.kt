package com.ahlawisnu.clippo.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.ahlawisnu.clippo.data.model.ClipboardItem
import kotlinx.coroutines.flow.Flow

@Dao
interface ClipboardDao {
    @Query("SELECT * FROM clipboard_items ORDER BY pinned DESC, timestamp DESC")
    fun observeAll(): Flow<List<ClipboardItem>>

    @Query("SELECT * FROM clipboard_items WHERE content = :content LIMIT 1")
    suspend fun findByContent(content: String): ClipboardItem?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: ClipboardItem)

    @Update
    suspend fun update(item: ClipboardItem)

    @Delete
    suspend fun delete(item: ClipboardItem)

    @Query("DELETE FROM clipboard_items WHERE locked = 0")
    suspend fun deleteAllUnlocked()

    @Query("DELETE FROM clipboard_items WHERE id IN (:ids) AND locked = 0")
    suspend fun deleteByIds(ids: List<String>)

    @Query("SELECT * FROM clipboard_items WHERE locked = 0 ORDER BY timestamp DESC")
    suspend fun getAllUnlocked(): List<ClipboardItem>
}