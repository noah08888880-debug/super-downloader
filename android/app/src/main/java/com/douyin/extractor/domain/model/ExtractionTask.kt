package com.douyin.extractor.domain.model

data class ExtractionTask(
    val id: String,
    val videoTitle: String,
    val videoFilePath: String,
    val audioFilePath: String,
    val status: ExtractionStatus = ExtractionStatus.QUEUED,
    val progress: Float = 0f,
    val errorMessage: String? = null,
    val createdTimestamp: Long = System.currentTimeMillis(),
    val completedTimestamp: Long? = null,
    val durationSeconds: Long = 0,
    val audioSizeBytes: Long = 0,
) {
    val isActive: Boolean
        get() = status == ExtractionStatus.EXTRACTING || status == ExtractionStatus.QUEUED

    val isTerminal: Boolean
        get() = status == ExtractionStatus.COMPLETED ||
                status == ExtractionStatus.FAILED ||
                status == ExtractionStatus.CANCELLED

    val formattedSize: String
        get() = DownloadTask.formatBytes(audioSizeBytes)

    val formattedDuration: String
        get() {
            val mins = durationSeconds / 60
            val secs = durationSeconds % 60
            return "%d:%02d".format(mins, secs)
        }
}
