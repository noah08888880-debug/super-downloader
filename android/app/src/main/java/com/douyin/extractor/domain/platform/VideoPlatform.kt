package com.douyin.extractor.domain.platform

import com.douyin.extractor.domain.model.VideoInfo
import okhttp3.Headers

interface VideoPlatform {
    val name: String
    val headers: Headers
    fun parse(input: String): VideoInfo
}
