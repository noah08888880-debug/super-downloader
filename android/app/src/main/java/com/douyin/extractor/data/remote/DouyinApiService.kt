package com.douyin.extractor.data.remote

import com.douyin.extractor.DouyinException
import com.douyin.extractor.domain.model.VideoInfo
import com.douyin.extractor.domain.platform.VideoPlatform
import com.douyin.extractor.util.DOUYIN_HEADERS
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Headers
import okhttp3.HttpUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DouyinApiService @Inject constructor(
    private val pythonRunner: PythonRunner,
) : VideoPlatform {

    override val name = "douyin"
    override val headers: Headers = DOUYIN_HEADERS

    private val cookieStore = ConcurrentHashMap<String, MutableList<Cookie>>()

    private val client = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .cookieJar(object : CookieJar {
            override fun loadForRequest(url: HttpUrl): List<Cookie> =
                cookieStore[url.host] ?: emptyList()
            override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
                cookieStore.getOrPut(url.host) { mutableListOf() }.apply {
                    cookies.forEach { c -> removeAll { it.name == c.name }; add(c) }
                }
            }
        })
        .build()

    /** Import cookies from Android WebView CookieManager into OkHttp CookieJar */
    fun syncCookiesFromWebView(url: String) {
        try {
            val host = java.net.URI(url).host ?: return
            val cookieStr = android.webkit.CookieManager.getInstance().getCookie(url) ?: return
            cookieStr.split(";").forEach { pair ->
                val kv = pair.trim().split("=", limit = 2)
                if (kv.size == 2) {
                    val cookie = Cookie.Builder()
                        .name(kv[0].trim())
                        .value(kv[1].trim())
                        .domain(host)
                        .build()
                    cookieStore.getOrPut(cookie.domain) { mutableListOf() }.apply {
                        removeAll { it.name == cookie.name }; add(cookie)
                    }
                }
            }
            // Also copy to iesdouyin.com since it's a separate domain
            if (host.contains("douyin.com") && !host.contains("iesdouyin")) {
                val iesCookies = cookieStr.split(";").mapNotNull { pair ->
                    val kv = pair.trim().split("=", limit = 2)
                    if (kv.size == 2) Cookie.Builder().name(kv[0].trim()).value(kv[1].trim())
                        .domain("www.iesdouyin.com").build() else null
                }
                cookieStore.getOrPut("www.iesdouyin.com") { mutableListOf() }.apply {
                    iesCookies.forEach { c -> removeAll { it.name == c.name }; add(c) }
                }
            }
        } catch (_: Exception) {}
    }

    private val urlPattern = Regex("""https?://\S+""")

    override fun parse(shareText: String): VideoInfo {
        // Try standard URL regex first, then fallback to manual extraction
        val url = urlPattern.find(shareText)?.value?.trim()
            ?: Regex("""https?://v\.douyin\.com/\S+""").find(shareText)?.value?.trim()
            ?: shareText.lines().firstOrNull { "douyin.com" in it }?.let { line ->
                Regex("""https?://\S+""").find(line)?.value
            }
            ?: throw DouyinException.InvalidLink("未找到有效的分享链接: ${shareText.take(80)}")

        val (videoId, redirectedUrl) = resolveShareUrl(url)

        // Try share page, fallback to redirect URL, fallback to note URL
        val urlsToTry = listOf(
            "https://www.iesdouyin.com/share/video/$videoId",
            "https://www.douyin.com/video/$videoId",
            redirectedUrl,
            "https://www.iesdouyin.com/share/note/$videoId",
            "https://www.douyin.com/note/$videoId",
        )

        var lastError: Exception? = null
        var html = ""
        var item: org.json.JSONObject? = null
        for (u in urlsToTry) {
            try {
                html = fetchPage(u)
                val hasRD = "_ROUTER_DATA" in html
                android.util.Log.d("DouyinAPI", "URL $u: hasRD=$hasRD, len=${html.length}")
                if (hasRD) {
                    val rd = extractRouterData(html)
                    item = try { extractItem(rd) } catch (_: Exception) { null }
                    android.util.Log.d("DouyinAPI", "item=${item != null}")
                    if (item != null) break
                }
            } catch (e: Exception) { lastError = e; android.util.Log.d("DouyinAPI", "err: ${e.message}") }
            Thread.sleep(300)  // Avoid burst requests triggering WAF rate limiting
        }

        // Fallback: try Python/Kotlin hybrid extractor
        if (item == null) {
            val pyResult = runBlocking { pythonRunner.extract(shareText) }
            if (pyResult != null) return pyResult
        }

        if (item == null) throw DouyinException.ParseFailed(
            lastError?.message ?: "无法解析视频/图集数据，该内容可能需要登录抖音账号"
        )
        val title = extractTitle(item, videoId)
        val description = item.optString("desc", "").trim().takeIf { it.isNotBlank() }

        val isGallery = isImageGallery(item)
        val videoUrl: String
        val imageUrls: List<String>
        val animatedUrls: Map<Int, String>
        var coverUrl: String? = null
        var videoQuality: String? = null

        if (isGallery) {
            videoUrl = ""
            val result = extractImageUrls(item)
            imageUrls = result.first
            animatedUrls = result.second
            if (imageUrls.isEmpty()) {
                throw DouyinException.ParseFailed("图片图集中未找到图片")
            }
        } else {
            // Video: select highest bitrate + extract HD cover
            val vr = extractBestVideo(item)
            videoUrl = vr.first
            videoQuality = vr.second
            imageUrls = emptyList()
            animatedUrls = emptyMap()
            coverUrl = extractCoverUrl(item)
        }

        return VideoInfo(
            url = if (isGallery) imageUrls.first() else videoUrl,
            title = title,
            videoId = videoId,
            contentType = if (isGallery) "gallery" else "video",
            imageUrls = imageUrls,
            animatedImageVideoUrls = animatedUrls,
            coverUrl = coverUrl,
            videoQuality = videoQuality,
            description = description,
        )
    }

    private fun resolveShareUrl(shareUrl: String): Pair<String, String> {
        val request = Request.Builder().url(shareUrl).headers(DOUYIN_HEADERS).build()
        val response = client.newCall(request).execute()
        val finalUrl = response.request.url.toString()
        response.close()
        val cleanUrl = finalUrl.split("?").first().trimEnd('/')
        val id = cleanUrl.split("/").last()
            .ifEmpty { throw DouyinException.ParseFailed("无法从链接中提取视频 ID: $finalUrl") }
        return Pair(id, cleanUrl)
    }

    private fun fetchPage(url: String): String {
        val request = Request.Builder().url(url).headers(DOUYIN_HEADERS).build()
        val response = client.newCall(request).execute()
        if (!response.isSuccessful)
            throw DouyinException.NetworkError("获取页面失败，HTTP ${response.code}")
        return response.body?.string()
            ?: throw DouyinException.NetworkError("获取页面内容为空")
    }

    private fun extractRouterData(html: String): JSONObject {
        val pattern = Regex(
            """window\._ROUTER_DATA\s*=\s*(.*?)\s*</script>""",
            RegexOption.DOT_MATCHES_ALL
        )
        val match = pattern.find(html)
            ?: throw DouyinException.ParseFailed("未在页面中找到视频数据，请检查链接是否有效")
        return JSONObject(match.groupValues[1].trim().trimEnd(';'))
    }

    /** Extract the first item from _ROUTER_DATA (shared by all extraction methods). */
    private fun extractItem(data: JSONObject): JSONObject {
        val loaderData = data.getJSONObject("loaderData")
        val pageData = loaderData.optJSONObject("video_(id)/page")
            ?: loaderData.optJSONObject("note_(id)/page")
            ?: throw DouyinException.ParseFailed("无法解析视频页面数据")
        return pageData.getJSONObject("videoInfoRes")
            .getJSONArray("item_list").getJSONObject(0)
    }

    /**
     * Get video download URL from play_addr (reliable, always works).
     * Also checks bit_rate[] for quality label display only (not for download URL).
     * Returns Pair(url, qualityLabel).
     */
    private fun extractBestVideo(item: JSONObject): Pair<String, String> {
        val video = item.getJSONObject("video")

        // Always use play_addr for download — it's the most reliable URL
        val playAddr = video.getJSONObject("play_addr")
        val urlList = playAddr.getJSONArray("url_list")
        val downloadUrl = urlList.getString(0).replace("playwm", "play")

        // Check bit_rate[] for quality label (display only)
        val bitRate = video.optJSONArray("bit_rate")
        var qualityLabel = ""
        if (bitRate != null && bitRate.length() > 0) {
            var maxBr = 0L
            for (i in 0 until bitRate.length()) {
                val br = bitRate.getJSONObject(i)
                val b = br.optLong("bit_rate", 0)
                if (b > maxBr) {
                    maxBr = b
                    qualityLabel = br.optString("gear_name", "").ifEmpty {
                        if (b >= 8_000_000) "4K"
                        else if (b >= 4_000_000) "2K"
                        else if (b >= 2_000_000) "1080p"
                        else if (b >= 800_000) "720p"
                        else "${b / 1000}kbps"
                    }
                }
            }
        }

        return Pair(downloadUrl, qualityLabel)
    }

    /**
     * Extract the best cover image URL. Priority order:
     * cover_original_scale > dynamic_cover > cover > origin_cover
     * Prefers /obj/ CDN URLs (uncompressed) for covers.
     */
    private fun extractCoverUrl(item: JSONObject): String? {
        val video = item.optJSONObject("video") ?: return null
        val coverKeys = listOf("cover_original_scale", "dynamic_cover", "cover", "origin_cover")
        for (key in coverKeys) {
            val cover = video.optJSONObject(key) ?: continue
            val urlList = cover.optJSONArray("url_list") ?: continue
            // Prefer /obj/ CDN (uncompressed original) for covers
            for (j in 0 until urlList.length()) {
                val url = urlList.getString(j)
                if ("/obj/" in url) return url
            }
            // Fallback: first non-/obj/ URL
            if (urlList.length() > 0) return urlList.getString(0)
        }
        return null
    }

    private fun extractTitle(item: JSONObject, videoId: String): String = try {
        val desc = item.optString("desc", "").trim()
        desc.ifEmpty { "douyin_$videoId" }.replace(Regex("""[\\/:*?"<>|]"""), "_")
    } catch (e: Exception) { "douyin_$videoId" }

    private fun isImageGallery(item: JSONObject): Boolean {
        val images = item.optJSONArray("images")
        return images != null && images.length() > 0
    }

    private fun extractImageUrls(item: JSONObject): Pair<List<String>, Map<Int, String>> {
        val images = item.optJSONArray("images") ?: return Pair(emptyList(), emptyMap())

        val urls = mutableListOf<String>()
        val animated = mutableMapOf<Int, String>()
        for (i in 0 until images.length()) {
            val img = images.getJSONObject(i)
            val urlList = img.getJSONArray("url_list")
            var selected = ""
            for (j in 0 until urlList.length()) {
                val c = urlList.getString(j)
                if (!c.contains("/obj/")) { selected = c; break }
            }
            if (selected.isEmpty()) selected = urlList.getString(0)
            if (selected.isEmpty() || selected.contains("/obj/")) continue

            val idx = urls.size
            urls.add(selected)

            val video = img.optJSONObject("video")
            if (video != null) {
                val playAddr = video.optJSONObject("play_addr")
                val videoList = playAddr?.optJSONArray("url_list")
                if (videoList != null && videoList.length() > 0)
                    animated[idx] = videoList.getString(0)
            }
        }
        return Pair(urls, animated)
    }
}
