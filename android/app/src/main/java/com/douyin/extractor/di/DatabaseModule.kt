package com.douyin.extractor.di

import android.content.Context
import androidx.room.Room
import com.douyin.extractor.data.local.AppDatabase
import com.douyin.extractor.data.local.dao.AudioExtractionDao
import com.douyin.extractor.data.local.dao.DownloadTaskDao
import com.douyin.extractor.data.local.dao.HistoryDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "douyin_extractor.db",
        )
            .fallbackToDestructiveMigration()
            .build()
    }

    @Provides
    fun provideHistoryDao(db: AppDatabase): HistoryDao {
        return db.historyDao()
    }

    @Provides
    fun provideDownloadTaskDao(db: AppDatabase): DownloadTaskDao {
        return db.downloadTaskDao()
    }

    @Provides
    fun provideAudioExtractionDao(db: AppDatabase): AudioExtractionDao {
        return db.audioExtractionDao()
    }
}
