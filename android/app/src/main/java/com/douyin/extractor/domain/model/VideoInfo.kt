package com.douyin.extractor.domain.model

data class VideoInfo(
    val url: String,
    val title: String,
    val videoId: String,
    val platform: String = "douyin",
    val contentType: String = "video",
    val imageUrls: List<String> = emptyList(),
    val animatedImageVideoUrls: Map<Int, String> = emptyMap(),
    val coverUrl: String? = null,
    val videoQuality: String? = null,
    val description: String? = null,
)
