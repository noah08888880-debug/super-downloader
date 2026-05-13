package com.douyin.extractor.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.douyin.extractor.data.local.AudioExtractionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AudioExtractionDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: AudioExtractionEntity): Long

    @Query("UPDATE audio_extraction_queue SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: String, status: String): Int

    @Query(
        """
        UPDATE audio_extraction_queue SET progress = :progress, status = :status WHERE id = :id
        """
    )
    suspend fun updateProgress(id: String, progress: Float, status: String): Int

    @Query(
        """
        UPDATE audio_extraction_queue SET status = :status, errorMessage = :error,
        completedTimestamp = :timestamp WHERE id = :id
        """
    )
    suspend fun updateFinished(id: String, status: String, error: String?, timestamp: Long): Int

    @Query(
        """
        UPDATE audio_extraction_queue SET durationSeconds = :durationSeconds,
        audioSizeBytes = :audioSizeBytes WHERE id = :id
        """
    )
    suspend fun updateAudioInfo(id: String, durationSeconds: Long, audioSizeBytes: Long): Int

    @Query("SELECT * FROM audio_extraction_queue ORDER BY createdTimestamp DESC")
    fun getAllFlow(): Flow<List<AudioExtractionEntity>>

    @Query("SELECT * FROM audio_extraction_queue WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): AudioExtractionEntity?

    @Query("DELETE FROM audio_extraction_queue WHERE id = :id")
    suspend fun deleteById(id: String): Int

    @Query("DELETE FROM audio_extraction_queue WHERE status IN ('COMPLETED', 'FAILED', 'CANCELLED')")
    suspend fun deleteTerminal(): Int
}
