package com.douyin.extractor.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.douyin.extractor.data.local.HistoryItem
import kotlinx.coroutines.flow.Flow

@Dao
interface HistoryDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: HistoryItem): Long

    @Update
    suspend fun update(item: HistoryItem): Int

    @Query("UPDATE history SET videoFilePath = :path, status = :status WHERE id = :id")
    suspend fun updateDownloaded(id: String, path: String, status: String): Int

    @Query(
        """
        UPDATE history SET transcriptText = :text, transcriptFilePath = :filePath,
        status = :status WHERE id = :id
        """
    )
    suspend fun updateTranscribed(id: String, text: String, filePath: String, status: String): Int

    @Query("SELECT * FROM history ORDER BY createdTimestamp DESC")
    fun getAllFlow(): Flow<List<HistoryItem>>

    @Query("SELECT * FROM history WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): HistoryItem?

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun deleteById(id: String): Int

    @Query("DELETE FROM history")
    suspend fun deleteAll(): Int
}
