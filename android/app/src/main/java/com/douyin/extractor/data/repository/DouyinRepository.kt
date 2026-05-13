package com.douyin.extractor.data.repository

import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import com.douyin.extractor.DouyinException
import com.douyin.extractor.data.remote.DouyinApiService
import com.douyin.extractor.domain.model.VideoInfo
import com.douyin.extractor.util.DOUYIN_HEADERS
import com.douyin.extractor.util.getVideoStorageDir
import com.douyin.extractor.util.sanitizeFilename
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DouyinRepository @Inject constructor(
    private val apiService: DouyinApiService,
    @ApplicationContext private val context: Context,
) {
    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    fun parseShareLink(shareText: String): VideoInfo {
        return apiService.parse(shareText)
    }

    fun downloadVideo(
        videoInfo: VideoInfo,
        headers: okhttp3.Headers = DOUYIN_HEADERS,
        onProgress: (Float, Long, Long) -> Unit,
    ): File {
        val request = Request.Builder()
            .url(videoInfo.url)
            .headers(headers)
            .build()

        val response = downloadClient.newCall(request).execute()
        if (!response.isSuccessful) {
            throw DouyinException.DownloadFailed("下载失败，HTTP ${response.code}")
        }

        val body = response.body
            ?: throw DouyinException.DownloadFailed("下载响应为空")

        val totalSize = body.contentLength()
        val dir = getVideoStorageDir(context)
        val file = File(dir, "${videoInfo.videoId}.mp4")

        body.byteStream().use { input ->
            file.outputStream().use { output ->
                val buffer = ByteArray(8192)
                var downloaded = 0L
                var bytesRead: Int
                while (input.read(buffer).also { bytesRead = it } != -1) {
                    output.write(buffer, 0, bytesRead)
                    downloaded += bytesRead
                    if (totalSize > 0) {
                        onProgress(
                            downloaded.toFloat() / totalSize,
                            downloaded,
                            totalSize
                        )
                    }
                }
            }
        }

        return file
    }

    suspend fun downloadImages(
        videoInfo: VideoInfo,
        onProgress: (current: Int, total: Int) -> Unit,
        headers: okhttp3.Headers = DOUYIN_HEADERS,
        animatedMode: Boolean = true,
    ): String = withContext(Dispatchers.IO) {
        val title = sanitizeFilename(videoInfo.title)
        val relativePath = "Pictures/DouyinGo/$title"
        val total = videoInfo.imageUrls.size

        for ((index, imageUrl) in videoInfo.imageUrls.withIndex()) {
            val i = index + 1
            val mp4Url = videoInfo.animatedImageVideoUrls[index]
            val isAnimated = animatedMode && mp4Url != null
            val downloadUrl = mp4Url ?: imageUrl
            val ext = if (isAnimated) "mp4" else "jpg"
            val mimeType = if (isAnimated) "video/mp4" else "image/jpeg"
            val displayName = "${title}_$i.$ext"

            val collection = if (isAnimated) MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            else MediaStore.Images.Media.EXTERNAL_CONTENT_URI

            val contentValues = ContentValues().apply {
                put(
                    if (isAnimated) MediaStore.Video.Media.DISPLAY_NAME
                    else MediaStore.Images.Media.DISPLAY_NAME,
                    displayName
                )
                put(
                    if (isAnimated) MediaStore.Video.Media.MIME_TYPE
                    else MediaStore.Images.Media.MIME_TYPE,
                    mimeType
                )
                put(
                    if (isAnimated) MediaStore.Video.Media.RELATIVE_PATH
                    else MediaStore.Images.Media.RELATIVE_PATH,
                    relativePath
                )
            }

            val uri = context.contentResolver.insert(collection, contentValues)
                ?: throw DouyinException.DownloadFailed("无法创建媒体文件 $displayName")

            var skipExisting = false
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    if (input.available() > 0) skipExisting = true
                }
            } catch (_: Exception) {}

            if (skipExisting) { onProgress(i, total); continue }

            val request = Request.Builder().url(downloadUrl).headers(headers).build()
            val response = downloadClient.newCall(request).execute()
            if (!response.isSuccessful) {
                context.contentResolver.delete(uri, null, null)
                throw DouyinException.DownloadFailed(
                    "下载 ${if (isAnimated) "动图" else "图片"} $i/$total 失败，HTTP ${response.code}"
                )
            }

            val body = response.body
                ?: throw DouyinException.DownloadFailed("下载响应为空")

            try {
                context.contentResolver.openOutputStream(uri)?.use { output ->
                    body.byteStream().use { input ->
                        input.copyTo(output)
                    }
                }
            } catch (e: Exception) {
                context.contentResolver.delete(uri, null, null)
                throw DouyinException.DownloadFailed(
                    "保存 ${if (isAnimated) "动图" else "图片"} $i/$total 失败: ${e.message}"
                )
            }
            response.close()

            onProgress(i, total)
        }

        return@withContext relativePath
    }

    suspend fun downloadSingleImage(
        imageUrl: String,
        title: String,
        index: Int,
        animatedMp4Url: String? = null,
        headers: okhttp3.Headers = DOUYIN_HEADERS,
        animatedMode: Boolean = true,
    ): Unit = withContext(Dispatchers.IO) {
        val safeTitle = sanitizeFilename(title)
        val relativePath = "Pictures/DouyinGo/$safeTitle"
        val isAnimated = animatedMode && animatedMp4Url != null
        val downloadUrl = animatedMp4Url ?: imageUrl
        val ext = if (isAnimated) "mp4" else "jpg"
        val mimeType = if (isAnimated) "video/mp4" else "image/jpeg"
        val displayName = "${safeTitle}_$index.$ext"

        val collection = if (isAnimated) MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        else MediaStore.Images.Media.EXTERNAL_CONTENT_URI

        val contentValues = ContentValues().apply {
            put(
                if (isAnimated) MediaStore.Video.Media.DISPLAY_NAME
                else MediaStore.Images.Media.DISPLAY_NAME,
                displayName
            )
            put(
                if (isAnimated) MediaStore.Video.Media.MIME_TYPE
                else MediaStore.Images.Media.MIME_TYPE,
                mimeType
            )
            put(
                if (isAnimated) MediaStore.Video.Media.RELATIVE_PATH
                else MediaStore.Images.Media.RELATIVE_PATH,
                relativePath
            )
        }

        val uri = context.contentResolver.insert(collection, contentValues)
            ?: throw DouyinException.DownloadFailed("无法创建媒体文件 $displayName")

        val request = Request.Builder().url(downloadUrl).headers(headers).build()
        val response = downloadClient.newCall(request).execute()
        if (!response.isSuccessful) {
            context.contentResolver.delete(uri, null, null)
            throw DouyinException.DownloadFailed("下载失败，HTTP ${response.code}")
        }

        val body = response.body
            ?: throw DouyinException.DownloadFailed("下载图片响应为空")

        try {
            context.contentResolver.openOutputStream(uri)?.use { output ->
                body.byteStream().use { input ->
                    input.copyTo(output)
                }
            }
        } catch (e: Exception) {
            context.contentResolver.delete(uri, null, null)
            throw DouyinException.DownloadFailed("保存图片失败: ${e.message}")
        }
        response.close()
    }

}
