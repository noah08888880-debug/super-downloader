package com.douyin.extractor.data.repository

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import com.douyin.extractor.DouyinException
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.nio.ByteBuffer
import javax.inject.Inject
import javax.inject.Singleton

data class AudioInfo(
    val durationSeconds: Long,
    val sizeBytes: Long,
)

@Singleton
class AudioRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun extractAudio(videoFile: File): File {
        val audioFile = File(videoFile.parent, videoFile.nameWithoutExtension + ".m4a")

        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(videoFile.absolutePath)
            val audioTrackIndex = findAudioTrack(extractor)
                ?: throw DouyinException.AudioExtractionFailed("视频中未找到音频轨道")

            val format = extractor.getTrackFormat(audioTrackIndex)
            val muxer = MediaMuxer(audioFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            extractor.selectTrack(audioTrackIndex)
            val outputTrackIndex = muxer.addTrack(format)
            muxer.start()

            val buffer = ByteBuffer.allocate(256 * 1024)
            val bufferInfo = android.media.MediaCodec.BufferInfo()

            while (true) {
                bufferInfo.offset = 0
                bufferInfo.size = extractor.readSampleData(buffer, 0)
                if (bufferInfo.size < 0) break

                bufferInfo.presentationTimeUs = extractor.sampleTime
                bufferInfo.flags = extractor.sampleFlags
                muxer.writeSampleData(outputTrackIndex, buffer, bufferInfo)
                extractor.advance()
            }

            muxer.stop()
            muxer.release()
            return audioFile
        } finally {
            extractor.release()
        }
    }

    fun getAudioInfo(audioFile: File): AudioInfo {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(audioFile.absolutePath)
            val durationMs = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION
            )?.toLongOrNull() ?: 0L
            AudioInfo(
                durationSeconds = durationMs / 1000,
                sizeBytes = audioFile.length(),
            )
        } catch (e: Exception) {
            AudioInfo(durationSeconds = 0, sizeBytes = audioFile.length())
        } finally {
            retriever.release()
        }
    }

    fun deleteFile(file: File) {
        if (file.exists()) file.delete()
    }

    private fun findAudioTrack(extractor: MediaExtractor): Int? {
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) return i
        }
        return null
    }
}
