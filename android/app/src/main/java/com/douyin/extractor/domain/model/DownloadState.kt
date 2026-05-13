package com.douyin.extractor.domain.model

sealed class DownloadState {
    data object Idle : DownloadState()
    data class InProgress(
        val progress: Float,
        val downloadedBytes: Long = 0,
        val totalBytes: Long = 0,
        val speedBytesPerSec: Long = 0,
    ) : DownloadState() {
        val downloadedMb: Float get() = downloadedBytes / 1_048_576f
        val totalMb: Float get() = totalBytes / 1_048_576f
        val formattedSpeed: String get() = DownloadTask.formatBytes(speedBytesPerSec) + "/s"
    }

    data class Complete(val filePath: String) : DownloadState()
    data class Error(val message: String) : DownloadState()
}
