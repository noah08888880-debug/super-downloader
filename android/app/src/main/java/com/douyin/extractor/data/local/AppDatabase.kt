package com.douyin.extractor.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.douyin.extractor.data.local.dao.AudioExtractionDao
import com.douyin.extractor.data.local.dao.DownloadTaskDao
import com.douyin.extractor.data.local.dao.HistoryDao

@Database(
    entities = [HistoryItem::class, DownloadTaskEntity::class, AudioExtractionEntity::class],
    version = 4,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun historyDao(): HistoryDao
    abstract fun downloadTaskDao(): DownloadTaskDao
    abstract fun audioExtractionDao(): AudioExtractionDao
}
