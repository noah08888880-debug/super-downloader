package com.douyin.extractor.data.remote

import android.util.Log
import com.douyin.extractor.DouyinException
import com.douyin.extractor.domain.model.VideoInfo
import com.douyin.extractor.domain.platform.VideoPlatform
import kotlinx.serialization.json.Json
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BiliApiService @Inject constructor() : VideoPlatform {

    companion object {
        private const val TAG = "BiliApiService"
        private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36"
        private const val PAGELIST_URL = "https://api.bilibili.com/x/player/pagelist"
        private const val NAV_URL = "https://api.bilibili.com/x/web-interface/nav"
        private const val PLAYURL_URL = "https://api.bilibili.com/x/player/wbi/playurl"

        // Wbi mixin key lookup table (fixed 64-entry)
        private val MIXIN_TAB = intArrayOf(
            46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35,
            27, 43, 5, 49, 33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41, 13,
            37, 48, 7, 16, 24, 55, 40, 61, 26, 17, 0, 1, 60, 51, 30, 4,
            22, 25, 54, 21, 56, 59, 6, 63, 57, 62, 11, 36, 20, 34, 44, 52,
        )

        // BV ID regex: 12-char string starting with BV
        private val BVID_REGEX = Regex("""BV[a-zA-Z0-9]{10}""")
        // b23.tv short link
        private val SHORT_REGEX = Regex("""b23\.tv/[a-zA-Z0-9]+""")
    }

    override val name = "bilibili"
    override val headers: Headers = Headers.Builder()
        .add("User-Agent", USER_AGENT)
        .add("Referer", "https://www.bilibili.com")
        .add("Origin", "https://www.bilibili.com")
        .build()

    private val client = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    override fun parse(input: String): VideoInfo {
        val bvid = extractBvid(input)
        val pages = getPageList(bvid)
        val firstPage = pages.firstOrNull()
            ?: throw DouyinException.ParseFailed("B站视频未找到分P信息")
        val cid = firstPage.cid

        // Get play URL with Wbi sign
        val playUrl = getPlayUrl(bvid, cid)
        val dash = playUrl.data?.dash
            ?: throw DouyinException.ParseFailed("B站视频未获取到DASH流信息")

        val bestVideo = dash.video.maxByOrNull { it.bandwidth }
            ?: throw DouyinException.ParseFailed("B站视频无可用视频流")
        val bestAudio = dash.audio.maxByOrNull { it.bandwidth }

        val title = sanitizeTitle(firstPage.part.ifEmpty { "bilibili_$bvid" })

        // For multi-P videos, embed the first page's CID in the video ID
        val videoId = if (pages.size > 1) "${bvid}_p${firstPage.page}" else bvid

        // Return video-only URL for now; audio URL stored for later DASH merge
        val desc = if (bestAudio != null) {
            "audio=${bestAudio.baseUrl}"
        } else ""

        val coverUrl = getCoverUrl(bvid)

        return VideoInfo(
            url = bestVideo.baseUrl,
            title = title,
            videoId = videoId,
            platform = name,
            coverUrl = coverUrl,
        )
    }

    /** Extract bvid from various URL formats */
    fun extractBvid(input: String): String {
        // Try BV ID directly
        val bvMatch = BVID_REGEX.find(input)
        if (bvMatch != null) return bvMatch.value

        // Try b23.tv short link
        val shortMatch = SHORT_REGEX.find(input)
        if (shortMatch != null) {
            val url = "https://${shortMatch.value}"
            val request = Request.Builder().url(url).headers(headers).build()
            val response = client.newCall(request).execute()
            val finalUrl = response.request.url.toString()
            response.close()
            val resolved = BVID_REGEX.find(finalUrl)
            if (resolved != null) return resolved.value
        }

        throw DouyinException.InvalidLink("无法从链接中提取B站视频ID，请使用 https://www.bilibili.com/video/BV... 格式")
    }

    /** Get page (part) list for a video */
    fun getPageList(bvid: String): List<BiliPage> {
        val url = "$PAGELIST_URL?bvid=$bvid"
        val request = Request.Builder().url(url).headers(headers).build()
        val response = client.newCall(request).execute()

        if (!response.isSuccessful) {
            throw DouyinException.NetworkError("获取B站分P列表失败，HTTP ${response.code}")
        }

        val body = response.body?.string() ?: throw DouyinException.NetworkError("B站响应为空")
        val parsed = json.decodeFromString<BiliPageListResponse>(body)
        if (parsed.code != 0) {
            throw DouyinException.ParseFailed("B站API错误: ${parsed.message}")
        }
        return parsed.data
    }

    /** Get DASH play URL with Wbi signature */
    fun getPlayUrl(bvid: String, cid: Long): BiliPlayUrlResponse {
        val wbiKeys = getWbiKeys()
        val params = mapOf(
            "bvid" to bvid,
            "cid" to cid.toString(),
            "qn" to "64",       // 720P (max without login)
            "fnval" to "4048",  // DASH + Dolby + FLAC + 8K + AV1
            "fnver" to "0",
            "fourk" to "1",
        )
        val signed = wbiSign(params, wbiKeys)

        val url = buildString {
            append(PLAYURL_URL)
            append("?")
            params.forEach { (k, v) -> append("$k=$v&") }
            append("w_rid=${signed.first}&wts=${signed.second}")
        }

        val request = Request.Builder().url(url).headers(headers).build()
        val response = client.newCall(request).execute()

        if (!response.isSuccessful) {
            throw DouyinException.NetworkError("获取B站视频流失败，HTTP ${response.code}")
        }

        val body = response.body?.string() ?: throw DouyinException.NetworkError("B站响应为空")
        val parsed = json.decodeFromString<BiliPlayUrlResponse>(body)
        if (parsed.code != 0) {
            throw DouyinException.ParseFailed("B站播放地址API错误: ${parsed.message}")
        }
        return parsed
    }

    /** Get Wbi image/sub keys for signing */
    private fun getWbiKeys(): Pair<String, String> {
        val request = Request.Builder().url(NAV_URL).headers(headers).build()
        val response = client.newCall(request).execute()

        if (!response.isSuccessful) {
            throw DouyinException.NetworkError("获取B站Wbi密钥失败")
        }

        val body = response.body?.string() ?: throw DouyinException.NetworkError("B站响应为空")
        val nav = json.decodeFromString<BiliNavResponse>(body)
        val wbi = nav.data?.wbiImg
            ?: throw DouyinException.ParseFailed("无法获取B站Wbi密钥")

        return Pair(wbi.imgKey, wbi.subKey)
    }

    /** Generate Wbi signature. Returns (w_rid, wts). */
    private fun wbiSign(params: Map<String, String>, keys: Pair<String, String>): Pair<String, String> {
        val mixinKey = deriveMixinKey(keys.first, keys.second)
        val wts = (System.currentTimeMillis() / 1000).toString()

        // Sort params by key, append wts, append mixin key
        val sorted = params.toSortedMap()
        val queryString = buildString {
            sorted.forEach { (k, v) -> append("${k}=${v}&") }
            append("wts=$wts")
            append(mixinKey)
        }

        val wRid = md5(queryString)
        return Pair(wRid, wts)
    }

    /** Derive 32-char mixin key from img_key and sub_key */
    private fun deriveMixinKey(imgKey: String, subKey: String): String {
        val combined = imgKey + subKey
        return MIXIN_TAB.take(32).map { combined.getOrElse(it) { '0' } }.joinToString("")
    }

    private fun md5(input: String): String {
        val digest = MessageDigest.getInstance("MD5")
        val bytes = digest.digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun getCoverUrl(bvid: String): String? {
        return try {
            val wbiKeys = getWbiKeys()
            val params = mapOf("bvid" to bvid)
            val signed = wbiSign(params, wbiKeys)
            val url = "https://api.bilibili.com/x/web-interface/view?bvid=$bvid&w_rid=${signed.first}&wts=${signed.second}"
            val req = Request.Builder().url(url).headers(headers).build()
            val resp = client.newCall(req).execute()
            if (!resp.isSuccessful) return null
            val body = resp.body?.string() ?: return null
            org.json.JSONObject(body).optJSONObject("data")?.optString("pic", null)
        } catch (e: Exception) {
            null
        }
    }

    private fun sanitizeTitle(title: String): String {
        return title.replace(Regex("""[\\/:*?"<>|]"""), "_").take(200)
    }
}
