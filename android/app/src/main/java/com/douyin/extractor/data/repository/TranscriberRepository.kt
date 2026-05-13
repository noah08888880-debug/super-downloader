package com.douyin.extractor.data.repository

import com.douyin.extractor.data.remote.SiliconFlowApiService
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TranscriberRepository @Inject constructor(
    private val apiService: SiliconFlowApiService,
    private val audioRepository: AudioRepository,
) {
    fun transcribeAudio(
        audioFile: File,
        apiKey: String,
        model: String,
    ): String {
        return apiService.transcribe(audioFile, apiKey, model)
    }
}
