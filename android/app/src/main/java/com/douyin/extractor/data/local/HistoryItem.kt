package com.douyin.extractor.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "history")
data class HistoryItem(
    @PrimaryKey val id: String,
    val title: String,
    val downloadUrl: String,
    val shareUrl: String,
    val videoFilePath: String? = null,
    val transcriptText: String? = null,
    val transcriptFilePath: String? = null,
    val createdTimestamp: Long = System.currentTimeMillis(),
    val status: String = STATUS_PARSED,
    val contentType: String = "video",
) {
    companion object {
        const val STATUS_PARSED = "parsed"
        const val STATUS_DOWNLOADED = "downloaded"
        const val STATUS_TRANSCRIBED = "transcribed"
    }
}
