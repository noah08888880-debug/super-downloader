package com.douyin.extractor.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.douyin.extractor.domain.model.ExtractionStatus
import com.douyin.extractor.domain.model.ExtractionTask

@Entity(tableName = "audio_extraction_queue")
data class AudioExtractionEntity(
    @PrimaryKey val id: String,
    val videoTitle: String,
    val videoFilePath: String,
    val audioFilePath: String,
    val status: String = ExtractionStatus.QUEUED.name,
    val progress: Float = 0f,
    val errorMessage: String? = null,
    val createdTimestamp: Long = System.currentTimeMillis(),
    val completedTimestamp: Long? = null,
    val durationSeconds: Long = 0,
    val audioSizeBytes: Long = 0,
)

fun AudioExtractionEntity.toDomain(): ExtractionTask = ExtractionTask(
    id = id,
    videoTitle = videoTitle,
    videoFilePath = videoFilePath,
    audioFilePath = audioFilePath,
    status = try { ExtractionStatus.valueOf(status) } catch (_: Exception) { ExtractionStatus.QUEUED },
    progress = progress,
    errorMessage = errorMessage,
    createdTimestamp = createdTimestamp,
    completedTimestamp = completedTimestamp,
    durationSeconds = durationSeconds,
    audioSizeBytes = audioSizeBytes,
)
