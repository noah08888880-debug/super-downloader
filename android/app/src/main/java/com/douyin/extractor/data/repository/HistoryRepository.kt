package com.douyin.extractor.data.repository

import com.douyin.extractor.data.local.HistoryItem
import com.douyin.extractor.data.local.dao.HistoryDao
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HistoryRepository @Inject constructor(
    private val dao: HistoryDao,
) {
    fun getAllFlow(): Flow<List<HistoryItem>> = dao.getAllFlow()

    suspend fun getById(id: String): HistoryItem? = dao.getById(id)

    suspend fun insertParsed(
        id: String,
        title: String,
        downloadUrl: String,
        shareUrl: String,
        contentType: String = "video",
    ) {
        dao.insert(
            HistoryItem(
                id = id,
                title = title,
                downloadUrl = downloadUrl,
                shareUrl = shareUrl,
                status = HistoryItem.STATUS_PARSED,
                contentType = contentType,
            )
        )
    }

    suspend fun updateDownloaded(id: String, videoPath: String) {
        dao.updateDownloaded(id, videoPath, HistoryItem.STATUS_DOWNLOADED)
    }

    suspend fun updateTranscribed(id: String, text: String, transcriptPath: String) {
        dao.updateTranscribed(id, text, transcriptPath, HistoryItem.STATUS_TRANSCRIBED)
    }

    suspend fun deleteById(id: String) = dao.deleteById(id)

    suspend fun deleteAll() = dao.deleteAll()
}
