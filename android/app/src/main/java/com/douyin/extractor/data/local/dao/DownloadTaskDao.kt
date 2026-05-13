package com.douyin.extractor.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.douyin.extractor.data.local.DownloadTaskEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadTaskDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: DownloadTaskEntity): Long

    @Query("UPDATE download_queue SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: String, status: String): Int

    @Query(
        """
        UPDATE download_queue SET downloadedBytes = :bytes, progress = :progress,
        speedBytesPerSec = :speed, status = :status WHERE id = :id
        """
    )
    suspend fun updateProgress(
        id: String, bytes: Long, progress: Float, speed: Long, status: String
    ): Int

    @Query(
        """
        UPDATE download_queue SET status = :status, errorMessage = :error,
        completedTimestamp = :timestamp WHERE id = :id
        """
    )
    suspend fun updateFinished(id: String, status: String, error: String?, timestamp: Long): Int

    @Query("UPDATE download_queue SET totalSize = :size WHERE id = :id")
    suspend fun updateTotalSize(id: String, size: Long): Int

    @Query("UPDATE download_queue SET filePath = :path WHERE id = :id")
    suspend fun updateFilePath(id: String, path: String): Int

    @Query("SELECT * FROM download_queue ORDER BY createdTimestamp DESC")
    fun getAllFlow(): Flow<List<DownloadTaskEntity>>

    @Query("SELECT * FROM download_queue WHERE status = :status ORDER BY createdTimestamp ASC")
    suspend fun getByStatus(status: String): List<DownloadTaskEntity>

    @Query("SELECT * FROM download_queue WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DownloadTaskEntity?

    @Query("SELECT COUNT(*) FROM download_queue WHERE status IN ('DOWNLOADING', 'QUEUED')")
    suspend fun countActive(): Int

    @Query("DELETE FROM download_queue WHERE id = :id")
    suspend fun deleteById(id: String): Int

    @Query("DELETE FROM download_queue WHERE status IN ('COMPLETED', 'FAILED', 'CANCELLED')")
    suspend fun deleteTerminal(): Int
}
