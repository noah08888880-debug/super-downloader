package com.douyin.extractor.data.downloader

import com.douyin.extractor.DouyinException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Multi-threaded downloader using HTTP Range requests.
 * Equivalent to DownKyi's MultiThreadDownloader + PartialDownloader.
 */
class ChunkedDownloader(
    private val client: OkHttpClient,
    private val chunkCount: Int = 4,
    private val minSizeForChunking: Long = 4 * 1024 * 1024L, // 4 MB minimum
) {
    companion object {
        private const val TAG = "ChunkedDownloader"
        private const val BUFFER_SIZE = 8192
    }

    /**
     * Downloads a file, using multi-threaded chunked download if the server supports Range.
     * Falls back to single-threaded download otherwise.
     */
    suspend fun download(
        url: String,
        destination: File,
        headers: Headers = Headers.headersOf(),
        onProgress: (downloadedBytes: Long, totalBytes: Long, speedBytesPerSec: Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        // First, probe the URL to get Content-Length and Accept-Ranges
        val probeRequest = Request.Builder()
            .url(url)
            .headers(headers)
            .head()
            .build()

        val probeResponse = client.newCall(probeRequest).execute()
        val totalSize = probeResponse.body?.contentLength() ?: -1
        val acceptRanges = probeResponse.header("Accept-Ranges")
        probeResponse.close()

        val supportsRange = "bytes".equals(acceptRanges, ignoreCase = true)
        val shouldChunk = supportsRange && totalSize >= minSizeForChunking

        if (shouldChunk) {
            downloadChunked(url, destination, headers, totalSize, onProgress)
        } else {
            downloadSingle(url, destination, headers, onProgress)
        }
    }

    private suspend fun downloadChunked(
        url: String,
        destination: File,
        headers: Headers,
        totalSize: Long,
        onProgress: (downloadedBytes: Long, totalBytes: Long, speedBytesPerSec: Long) -> Unit,
    ): File {
        val tempDir = File(destination.parent, ".tmp_${destination.name}")
        tempDir.mkdirs()

        val actualChunks = minOf(chunkCount, ((totalSize / minSizeForChunking).toInt()).coerceAtLeast(1))
        val chunkSize = totalSize / actualChunks
        val totalDownloaded = AtomicLong(0)
        val cancelled = AtomicBoolean(false)
        val speedTracker = SpeedTracker()

        val chunkFiles = (0 until actualChunks).map { index ->
            val start = index * chunkSize
            val end = if (index == actualChunks - 1) totalSize - 1 else (index + 1) * chunkSize - 1
            val chunkFile = File(tempDir, "part_$index")
            Triple(index, start to end, chunkFile)
        }

        try {
            coroutineScope {
                chunkFiles.map { (index, range, chunkFile) ->
                    async {
                        if (cancelled.get()) return@async

                        downloadChunk(
                            url = url,
                            headers = headers,
                            rangeStart = range.first,
                            rangeEnd = range.second,
                            outputFile = chunkFile,
                            onByteDownloaded = { bytesIncrement ->
                                val total = totalDownloaded.addAndGet(bytesIncrement)
                                speedTracker.record(bytesIncrement)
                                onProgress(total, totalSize, speedTracker.speedBytesPerSec)
                            },
                            cancelled = cancelled,
                        )
                    }
                }.awaitAll()
            }

            // Merge chunks
            mergeChunks(chunkFiles.map { it.third }, destination, totalSize)
            return destination
        } catch (e: CancellationException) {
            cancelled.set(true)
            throw DouyinException.DownloadFailed("下载已取消")
        } catch (e: Exception) {
            cancelled.set(true)
            throw when (e) {
                is DouyinException -> e
                else -> DouyinException.DownloadFailed("分段下载失败: ${e.message}")
            }
        } finally {
            // Cleanup temp files
            tempDir.deleteRecursively()
        }
    }

    private suspend fun downloadSingle(
        url: String,
        destination: File,
        headers: Headers,
        onProgress: (downloadedBytes: Long, totalBytes: Long, speedBytesPerSec: Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .headers(headers)
            .build()

        val response = client.newCall(request).execute()
        if (!response.isSuccessful) {
            throw DouyinException.DownloadFailed("下载失败，HTTP ${response.code}")
        }

        val body = response.body ?: throw DouyinException.DownloadFailed("下载响应为空")
        val totalSize = body.contentLength()
        val speedTracker = SpeedTracker()

        body.byteStream().use { input ->
            destination.outputStream().use { output ->
                val buffer = ByteArray(BUFFER_SIZE)
                var downloaded = 0L
                var bytesRead: Int
                while (input.read(buffer).also { bytesRead = it } != -1) {
                    output.write(buffer, 0, bytesRead)
                    downloaded += bytesRead
                    speedTracker.record(bytesRead.toLong())
                    onProgress(downloaded, totalSize, speedTracker.speedBytesPerSec)
                }
            }
        }

        response.close()
        destination
    }

    private fun downloadChunk(
        url: String,
        headers: Headers,
        rangeStart: Long,
        rangeEnd: Long,
        outputFile: File,
        onByteDownloaded: (Long) -> Unit,
        cancelled: AtomicBoolean,
    ) {
        val rangeHeader = "bytes=$rangeStart-$rangeEnd"
        val request = Request.Builder()
            .url(url)
            .headers(headers)
            .header("Range", rangeHeader)
            .build()

        val response = client.newCall(request).execute()
        if (!response.isSuccessful && response.code != 206) {
            throw DouyinException.DownloadFailed("分片下载失败，HTTP ${response.code}")
        }

        val body = response.body
            ?: throw DouyinException.DownloadFailed("分片响应为空")

        body.byteStream().use { input ->
            outputFile.outputStream().use { output ->
                val buffer = ByteArray(BUFFER_SIZE)
                var bytesRead: Int
                while (input.read(buffer).also { bytesRead = it } != -1) {
                    if (cancelled.get()) {
                        response.close()
                        return
                    }
                    output.write(buffer, 0, bytesRead)
                    onByteDownloaded(bytesRead.toLong())
                }
            }
        }
        response.close()
    }

    private fun mergeChunks(chunkFiles: List<File>, destination: File, totalSize: Long) {
        if (chunkFiles.size == 1) {
            chunkFiles.first().copyTo(destination, overwrite = true)
            return
        }

        val buf = ByteArray(32768)
        RandomAccessFile(destination, "rw").use { raf ->
            raf.setLength(totalSize)
            chunkFiles.forEachIndexed { index, chunkFile ->
                val offset = index * (totalSize / chunkFiles.size)
                raf.seek(offset)
                chunkFile.inputStream().use { input ->
                    var bytesRead: Int
                    while (input.read(buf).also { bytesRead = it } != -1) {
                        raf.write(buf, 0, bytesRead)
                    }
                }
            }
        }
    }

    /**
     * Tracks download speed using a 10-sample sliding window (like DownKyi's PartialDownloader).
     */
    private class SpeedTracker {
        private val samples = ArrayDeque<Pair<Long, Long>>(10) // (timestamp, bytes)
        private val maxSamples = 10

        @Volatile
        var speedBytesPerSec: Long = 0
            private set

        fun record(bytes: Long) {
            synchronized(this) {
                val now = System.currentTimeMillis()
                samples.addLast(now to bytes)
                if (samples.size > maxSamples) {
                    samples.removeFirst()
                }

                // Calculate speed from samples
                if (samples.size >= 2) {
                    val first = samples.first()
                    val last = samples.last()
                    val timeSpan = last.first - first.first
                    val bytesSpan = samples.sumOf { it.second }
                    speedBytesPerSec = if (timeSpan > 0) {
                        (bytesSpan * 1000) / timeSpan
                    } else {
                        0
                    }
                }
            }
        }
    }
}
