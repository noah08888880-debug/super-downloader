package com.douyin.extractor.domain.model

enum class ExtractionStatus {
    QUEUED,
    EXTRACTING,
    COMPLETED,
    FAILED,
    CANCELLED,
}
