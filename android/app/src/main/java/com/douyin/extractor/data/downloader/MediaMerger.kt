package com.douyin.extractor.data.downloader

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import com.douyin.extractor.DouyinException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Muxes separate video and audio tracks into a single MP4 file.
 * Uses Android's MediaExtractor + MediaMuxer (pure remux, no re-encoding).
 * Equivalent to DownKyi's FFmpegHelper.mergeAudioVideo().
 */
@Singleton
class MediaMerger @Inject constructor() {

    suspend fun mergeAudioVideo(
        videoFile: File,
        audioFile: File,
        outputFile: File,
    ): File = withContext(Dispatchers.IO) {
        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        val muxer = MediaMuxer(
            outputFile.absolutePath,
            MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4,
        )

        try {
            videoExtractor.setDataSource(videoFile.absolutePath)
            audioExtractor.setDataSource(audioFile.absolutePath)

            val videoTrackIndex = findTrack(videoExtractor, "video/") {
                // Prefer H.264/HEVC video tracks
                it.startsWith("video/avc") || it.startsWith("video/hevc") || it.startsWith("video/mp4")
            } ?: throw DouyinException.DownloadFailed("视频文件中未找到有效视频轨道")

            val audioTrackIndex = findTrack(audioExtractor, "audio/") {
                // Prefer AAC audio
                it.contains("mp4a") || it.startsWith("audio/")
            } ?: throw DouyinException.DownloadFailed("音频文件中未找到有效音频轨道")

            val videoFormat = videoExtractor.getTrackFormat(videoTrackIndex)
            val audioFormat = audioExtractor.getTrackFormat(audioTrackIndex)

            val outputVideoIndex = muxer.addTrack(videoFormat)
            val outputAudioIndex = muxer.addTrack(audioFormat)
            muxer.start()

            // Write all video samples
            videoExtractor.selectTrack(videoTrackIndex)
            writeAllSamples(videoExtractor, muxer, outputVideoIndex)
            videoExtractor.unselectTrack(videoTrackIndex)

            // Write all audio samples
            audioExtractor.selectTrack(audioTrackIndex)
            writeAllSamples(audioExtractor, muxer, outputAudioIndex)
            audioExtractor.unselectTrack(audioTrackIndex)

            muxer.stop()

            if (!outputFile.exists() || outputFile.length() == 0L) {
                throw DouyinException.DownloadFailed("音视频合成失败")
            }

            outputFile
        } finally {
            videoExtractor.release()
            audioExtractor.release()
            try { muxer.release() } catch (_: Exception) {}
        }
    }

    private fun findTrack(
        extractor: MediaExtractor,
        mimePrefix: String,
        extraFilter: (String) -> Boolean = { true },
    ): Int? {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith(mimePrefix) && extraFilter(mime)) return i
        }
        return null
    }

    private fun writeAllSamples(
        extractor: MediaExtractor,
        muxer: MediaMuxer,
        outputTrackIndex: Int,
    ) {
        val buffer = ByteBuffer.allocate(256 * 1024)
        val bufferInfo = MediaCodec.BufferInfo()

        while (true) {
            buffer.clear()
            bufferInfo.offset = 0
            bufferInfo.size = extractor.readSampleData(buffer, 0)

            if (bufferInfo.size < 0) break

            bufferInfo.presentationTimeUs = extractor.sampleTime
            bufferInfo.flags = extractor.sampleFlags
            muxer.writeSampleData(outputTrackIndex, buffer, bufferInfo)
            extractor.advance()
        }
    }
}
