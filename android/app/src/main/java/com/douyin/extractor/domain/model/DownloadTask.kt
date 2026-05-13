package com.douyin.extractor.domain.model

data class DownloadTask(
    val id: String,
    val url: String,
    val title: String,
    val platform: String = "douyin",
    val filePath: String,
    val totalSize: Long = 0,
    val downloadedBytes: Long = 0,
    val status: DownloadStatus = DownloadStatus.PENDING,
    val progress: Float = 0f,
    val speedBytesPerSec: Long = 0,
    val errorMessage: String? = null,
    val createdTimestamp: Long = System.currentTimeMillis(),
    val completedTimestamp: Long? = null,
    /** Number of parallel chunks for this download */
    val chunkCount: Int = 4,
) {
    val isActive: Boolean
        get() = status == DownloadStatus.DOWNLOADING || status == DownloadStatus.QUEUED

    val isTerminal: Boolean
        get() = status == DownloadStatus.COMPLETED ||
            status == DownloadStatus.FAILED ||
            status == DownloadStatus.CANCELLED

    val formattedSize: String
        get() = formatBytes(totalSize)

    val formattedDownloaded: String
        get() = formatBytes(downloadedBytes)

    companion object {
        fun formatBytes(bytes: Long): String {
            if (bytes <= 0) return "0 B"
            val units = arrayOf("B", "KB", "MB", "GB")
            var value = bytes.toDouble()
            var unitIndex = 0
            while (value >= 1024 && unitIndex < units.size - 1) {
                value /= 1024
                unitIndex++
            }
            return "%.1f %s".format(value, units[unitIndex])
        }
    }
}
