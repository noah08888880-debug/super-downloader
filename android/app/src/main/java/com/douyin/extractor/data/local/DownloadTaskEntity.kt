package com.douyin.extractor.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.douyin.extractor.domain.model.DownloadStatus

@Entity(tableName = "download_queue")
data class DownloadTaskEntity(
    @PrimaryKey val id: String,
    val url: String,
    val title: String,
    val platform: String,
    val filePath: String,
    val totalSize: Long,
    val downloadedBytes: Long = 0,
    val status: String = DownloadStatus.PENDING.name,
    val progress: Float = 0f,
    val speedBytesPerSec: Long = 0,
    val errorMessage: String? = null,
    val createdTimestamp: Long = System.currentTimeMillis(),
    val completedTimestamp: Long? = null,
    val chunkCount: Int = 4,
)
