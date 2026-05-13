package com.douyin.extractor.data.repository

import android.content.Context
import android.util.Log
import com.douyin.extractor.DouyinException
import com.douyin.extractor.data.downloader.ChunkedDownloader
import com.douyin.extractor.data.downloader.MediaMerger
import com.douyin.extractor.data.remote.BiliApiService
import com.douyin.extractor.data.remote.BiliDashStream
import com.douyin.extractor.domain.model.VideoInfo
import com.douyin.extractor.util.getVideoStorageDir
import com.douyin.extractor.util.sanitizeFilename
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Headers
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BiliRepository @Inject constructor(
    private val apiService: BiliApiService,
    private val mediaMerger: MediaMerger,
    @ApplicationContext private val context: Context,
) {
    companion object {
        private const val TAG = "BiliRepository"
    }

    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    fun parseShareLink(shareText: String): VideoInfo {
        return apiService.parse(shareText)
    }

    /**
     * Full DASH download + merge pipeline.
     * Downloads the best video and audio streams, then merges into a single MP4.
     */
    suspend fun downloadAndMerge(
        videoInfo: VideoInfo,
        onProgress: (Float, Long, Long, Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val bvid = videoInfo.videoId.takeWhile { it != '_' }
        val pages = apiService.getPageList(bvid)
        val firstPage = pages.firstOrNull()
            ?: throw DouyinException.DownloadFailed("未找到分P信息")
        val playUrl = apiService.getPlayUrl(bvid, firstPage.cid)
        val dash = playUrl.data?.dash
            ?: throw DouyinException.DownloadFailed("未获取到DASH流")

        val videoStream = dash.video.maxByOrNull { it.bandwidth }
            ?: throw DouyinException.DownloadFailed("无可用视频流")
        val audioStream = dash.audio.maxByOrNull { it.bandwidth }
            ?: throw DouyinException.DownloadFailed("无可用音频流")

        val dir = getVideoStorageDir(context)
        val baseName = sanitizeFilename(videoInfo.title)
        val videoFile = File(dir, "${baseName}_video.tmp")
        val audioFile = File(dir, "${baseName}_audio.tmp")
        val outputFile = File(dir, "${baseName}_${bvid}.mp4")

        try {
            // Download video track
            val vDownloader = ChunkedDownloader(client = downloadClient)
            vDownloader.download(
                url = videoStream.baseUrl,
                destination = videoFile,
                headers = apiService.headers,
                onProgress = { d, t, s -> onProgress(0.45f, d, t, s) },
            )

            // Download audio track
            val aDownloader = ChunkedDownloader(client = downloadClient, chunkCount = 2)
            aDownloader.download(
                url = audioStream.baseUrl,
                destination = audioFile,
                headers = apiService.headers,
                onProgress = { d, t, s -> onProgress(0.45f, d, t, s) },
            )

            // Merge
            onProgress(0.9f, 0, 0, 0)
            mediaMerger.mergeAudioVideo(videoFile, audioFile, outputFile)

            onProgress(1f, outputFile.length(), outputFile.length(), 0)
            Log.d(TAG, "DASH download complete: ${outputFile.absolutePath}")
            outputFile
        } finally {
            videoFile.delete()
            audioFile.delete()
        }
    }

    /**
     * Simple single-stream download (video only, no audio merge).
     */
    suspend fun downloadVideo(
        videoInfo: VideoInfo,
        onProgress: (Float, Long, Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val bvid = videoInfo.videoId.takeWhile { it != '_' }
        val pages = apiService.getPageList(bvid)
        val firstPage = pages.firstOrNull()
            ?: throw DouyinException.DownloadFailed("未找到分P信息")

        val playUrl = apiService.getPlayUrl(bvid, firstPage.cid)
        val dash = playUrl.data?.dash
            ?: throw DouyinException.DownloadFailed("未获取到DASH流")

        val videoStream = dash.video.maxByOrNull { it.bandwidth }
            ?: throw DouyinException.DownloadFailed("无可用视频流")

        val dir = getVideoStorageDir(context)
        val outputFile = File(dir, "${sanitizeFilename(videoInfo.title)}_${bvid}.mp4")

        val downloader = ChunkedDownloader(client = downloadClient)
        downloader.download(
            url = videoStream.baseUrl,
            destination = outputFile,
            headers = apiService.headers,
            onProgress = { d, t, s -> onProgress(
                if (t > 0) d.toFloat() / t else 0f, d, t
            )},
        )

        Log.d(TAG, "Video-only download complete: ${outputFile.absolutePath}")
        outputFile
    }
}
