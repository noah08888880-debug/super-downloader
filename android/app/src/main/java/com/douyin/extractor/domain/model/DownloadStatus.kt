package com.douyin.extractor.domain.model

enum class DownloadStatus {
    /** Not yet added to active queue */
    PENDING,
    /** In queue, waiting to start */
    QUEUED,
    /** Actively downloading */
    DOWNLOADING,
    /** User paused */
    PAUSED,
    /** Download completed successfully */
    COMPLETED,
    /** Download failed */
    FAILED,
    /** User cancelled */
    CANCELLED,
}
