package com.douyin.extractor.domain.platform

import com.douyin.extractor.data.remote.BiliApiService
import com.douyin.extractor.data.remote.DouyinApiService
import com.douyin.extractor.data.remote.XhsApiService
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlatformRouter @Inject constructor(
    private val douyinApi: DouyinApiService,
    private val biliApi: BiliApiService,
    private val xhsApi: XhsApiService,
) {
    private val biliPattern = Regex("""bilibili\.com|b23\.tv|acg\.tv""")
    private val xhsPattern = Regex("""xhslink\.com|xiaohongshu\.com""")

    fun isBilibili(input: String): Boolean = biliPattern.containsMatchIn(input)

    fun resolve(input: String): VideoPlatform = when {
        biliPattern.containsMatchIn(input) -> biliApi
        xhsPattern.containsMatchIn(input) -> xhsApi
        else -> douyinApi
    }
}
