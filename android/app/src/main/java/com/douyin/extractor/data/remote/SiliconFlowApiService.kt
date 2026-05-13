package com.douyin.extractor.data.remote

import com.douyin.extractor.DouyinException
import com.douyin.extractor.util.DEFAULT_MODEL
import com.douyin.extractor.util.SILICONFLOW_TRANSCRIBE_URL
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SiliconFlowApiService @Inject constructor() {

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    fun transcribe(audioFile: File, apiKey: String, model: String = DEFAULT_MODEL): String {
        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                audioFile.name,
                audioFile.asRequestBody(mimeTypeForFile(audioFile).toMediaType())
            )
            .addFormDataPart("model", model)
            .build()

        val request = Request.Builder()
            .url(SILICONFLOW_TRANSCRIBE_URL)
            .header("Authorization", "Bearer $apiKey")
            .post(requestBody)
            .build()

        val response = client.newCall(request).execute()
        val body = response.body?.string()
            ?: throw DouyinException.TranscriptionFailed("转录响应为空")

        if (!response.isSuccessful) {
            throw DouyinException.TranscriptionFailed(
                "转录请求失败，HTTP ${response.code}: $body"
            )
        }

        val json = JSONObject(body)
        return json.optString("text", "").ifEmpty {
            throw DouyinException.TranscriptionFailed("转录结果中未找到文本内容")
        }
    }

    private fun mimeTypeForFile(file: File): String {
        return when (file.extension.lowercase()) {
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "aac" -> "audio/aac"
            "wav" -> "audio/wav"
            "ogg" -> "audio/ogg"
            else -> "audio/mpeg"
        }
    }
}
