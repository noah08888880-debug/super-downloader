package com.douyin.extractor.data.remote

import com.douyin.extractor.DouyinException
import com.douyin.extractor.domain.model.VideoInfo
import com.douyin.extractor.domain.platform.VideoPlatform
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.ArrayDeque
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class XhsApiService @Inject constructor() : VideoPlatform {

    override val name = "xhs"

    private val cookieStore = ConcurrentHashMap<String, MutableList<Cookie>>()

    // Shared client with CookieJar — downloads reuse page session cookies
    val httpClient = OkHttpClient.Builder()
        .followRedirects(true).followSslRedirects(true)
        .connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS)
        .cookieJar(object : CookieJar {
            override fun loadForRequest(url: HttpUrl): List<Cookie> = cookieStore[url.host] ?: emptyList()
            override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
                cookieStore.getOrPut(url.host) { mutableListOf() }.apply {
                    cookies.forEach { c: Cookie -> removeAll { it.name == c.name }; add(c) }
                }
            }
        })
        .build()

    // Mobile UA for page fetch (parser needs mobile version of the page)
    override val headers: Headers = Headers.Builder()
        .add("User-Agent", XHS_PARSE_UA)
        .add("Referer", "https://www.xiaohongshu.com/")
        .add("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
        .build()

    // Desktop Chrome UA for file downloads (CDN checks UA, rejects mobile for video files)
    val downloadHeaders: Headers = Headers.Builder()
        .add("User-Agent", XHS_DOWNLOAD_UA)
        .add("Referer", "https://www.xiaohongshu.com/")
        .add("Accept", "text/html,application/xhtml+xml,application/xml;q=1.0,image/avif,image/webp,image/apng,*/*;q=1.0")
        .build()

    private val urlPattern = Regex(
        """http[s]?://(?:[a-zA-Z]|[0-9]|[$-_@.&+]|[!*\(\),]|(?:%[0-9a-fA-F][0-9a-fA-F]))+"""
    )
    private val postIdPattern = Regex("""/explore/([a-zA-Z0-9]+)|/discovery/item/([a-zA-Z0-9]+)""")

    // Fallback: extract last path component as postId (matching XHS Downloader approach)
    private fun extractPostIdFallback(url: String): String {
        val clean = url.split("?").first().trimEnd('/')
        return clean.split("/").last()
    }

    override fun parse(shareText: String): VideoInfo {
        val rawUrl = urlPattern.find(shareText)?.value
            ?: throw DouyinException.InvalidLink("未找到有效的小红书链接")

        // Ensure https://
        val url = if (rawUrl.startsWith("http://")) rawUrl.replaceFirst("http://", "https://") else rawUrl

        // Resolve short links
        val resolvedUrl = if ("xhslink.com" in url) resolveShortUrl(url) else url
        val postId = extractPostId(resolvedUrl)
            ?: throw DouyinException.ParseFailed("无法提取笔记 ID: $resolvedUrl")

        // Fetch and parse page
        val html = fetchPage(resolvedUrl)
        val root = parseInitialState(html)
            ?: throw DouyinException.ParseFailed("无法解析页面数据，请尝试重新解析")

        val note = findNoteObject(root)
            ?: throw DouyinException.ParseFailed("未找到笔记数据")

        val title = note.optString("title", "").ifEmpty { note.optString("displayTitle", "") }
        val description = note.optString("desc", "").takeIf { it.isNotBlank() && it != title }
        val videoObj = note.optJSONObject("video")
        val isVideo = videoObj != null

        val imageUrls = mutableListOf<String>()
        var videoUrl = ""

        if (isVideo && videoObj != null) {
            // Try multiple sources for video URL (in priority order)
            // 1. consumer.originVideoKey → CDN URL
            videoObj.optJSONObject("consumer")?.optString("originVideoKey", "")?.let { key ->
                if (key.isNotEmpty()) videoUrl = "https://sns-video-bd.xhscdn.com/$key"
            }
            // 2. media.stream.h265[0].masterUrl
            if (videoUrl.isEmpty()) {
                videoObj.optJSONObject("media")?.optJSONObject("stream")?.optJSONArray("h265")?.let { arr ->
                    for (j in 0 until arr.length()) {
                        val item = arr.optJSONObject(j)
                        val u = item?.optString("masterUrl", "") ?: item?.optString("url", "") ?: ""
                        if (u.isNotEmpty()) { videoUrl = u; break }
                    }
                }
            }
            // 3. media.stream.h264[0].masterUrl
            if (videoUrl.isEmpty()) {
                videoObj.optJSONObject("media")?.optJSONObject("stream")?.optJSONArray("h264")?.let { arr ->
                    for (j in 0 until arr.length()) {
                        val item = arr.optJSONObject(j)
                        val u = item?.optString("masterUrl", "") ?: item?.optString("url", "") ?: ""
                        if (u.isNotEmpty()) { videoUrl = u; break }
                    }
                }
            }
        }

        // Extract images (for both video covers and gallery notes)
        val animatedUrls = mutableMapOf<Int, String>()
        val imgList = note.optJSONArray("imageList")
        if (imgList != null) {
            for (i in 0 until imgList.length()) {
                val img = imgList.optJSONObject(i) ?: continue
                val u = img.optString("urlDefault", "").ifEmpty { img.optString("url", "") }
                if (u.isNotEmpty()) imageUrls.add(transformCdnUrl(u))

                // Extract live photo MP4 if present
                if (img.optBoolean("livePhoto", false)) {
                    val streamObj = img.optJSONObject("stream")
                    val h264Arr = streamObj?.optJSONArray("h264")
                    if (h264Arr != null && h264Arr.length() > 0) {
                        val master = h264Arr.optJSONObject(0)?.optString("masterUrl", "") ?: ""
                        if (master.isNotEmpty()) animatedUrls[i] = master
                    }
                }
            }
        }

        // If no video URL found but has images, it's a gallery not a video
        val actualIsVideo = videoUrl.isNotEmpty()

        if (videoUrl.isEmpty() && imageUrls.isEmpty())
            throw DouyinException.ParseFailed("未找到可下载的媒体文件")

        val coverUrl = imageUrls.firstOrNull()

        return VideoInfo(
            url = if (actualIsVideo) videoUrl else imageUrls.firstOrNull() ?: "",
            title = title.ifEmpty { "xhs_$postId" },
            videoId = postId,
            platform = "xhs",
            contentType = if (actualIsVideo) "video" else "gallery",
            imageUrls = imageUrls,
            animatedImageVideoUrls = animatedUrls,
            coverUrl = coverUrl,
            description = description,
        )
    }

    // ---- URL helpers ----

    private fun resolveShortUrl(shortUrl: String): String {
        val req = Request.Builder().url(shortUrl).headers(headers).build()
        val resp = httpClient.newCall(req).execute()
        val final = resp.request.url.toString()
        resp.close()
        return final
    }

    private fun extractPostId(url: String): String? {
        postIdPattern.find(url)?.let {
            return it.groupValues[1].ifEmpty { it.groupValues[2] }
        }
        // Fallback: last path segment
        return extractPostIdFallback(url).takeIf { it.isNotBlank() }
    }

    private fun fetchPage(url: String): String {
        val req = Request.Builder().url(url).headers(headers).build()
        val resp = httpClient.newCall(req).execute()
        if (!resp.isSuccessful) throw DouyinException.NetworkError("获取页面失败，HTTP ${resp.code}")
        return resp.body?.string() ?: throw DouyinException.NetworkError("页面内容为空")
    }

    // ---- __INITIAL_STATE__ parser ----

    private fun parseInitialState(html: String): JSONObject? {
        val start = html.indexOf("window.__INITIAL_STATE__")
            .takeIf { it >= 0 } ?: return null
        val end = html.indexOf("</script>", start).takeIf { it >= 0 } ?: return null
        val snippet = html.substring(start, end)
        val eq = snippet.indexOf("=").takeIf { it >= 0 } ?: return null
        val after = snippet.substring(eq + 1).trim()
        val jsObj = extractBalancedBraces(after) ?: after
        val json = replaceJsUndefined(jsObj)
        return try { JSONObject(json) } catch (e: Exception) { null }
    }

    private fun extractBalancedBraces(s: String): String? {
        var inStr = false; var quote = ' '; var esc = false
        var depth = 0; var start = -1
        for ((i, c) in s.withIndex()) {
            when {
                inStr -> {
                    if (esc) { esc = false; continue }
                    if (c == '\\') { esc = true; continue }
                    if (c == quote) { inStr = false; quote = ' ' }
                }
                c == '"' || c == '\'' -> { inStr = true; quote = c }
                c == '{' -> { if (depth == 0) start = i; depth++ }
                c == '}' -> {
                    if (depth > 0) { depth--; if (depth == 0 && start >= 0) return s.substring(start, i + 1) }
                }
            }
        }
        return null
    }

    private fun replaceJsUndefined(input: String): String {
        if ("undefined" !in input) return input
        val sb = StringBuilder(input.length)
        var inStr = false; var quote = ' '; var esc = false
        var i = 0
        while (i < input.length) {
            val c = input[i]
            when {
                inStr -> {
                    sb.append(c)
                    if (esc) { esc = false; i++; continue }
                    if (c == '\\') esc = true
                    else if (c == quote) { inStr = false; quote = ' ' }
                    i++
                }
                c == '"' || c == '\'' -> { inStr = true; quote = c; sb.append(c); i++ }
                input.startsWith("undefined", i) && (i == 0 || !isIdentChar(input[i - 1]))
                    && (i + 9 >= input.length || !isIdentChar(input[i + 9])) -> {
                    sb.append("null"); i += 9
                }
                else -> { sb.append(c); i++ }
            }
        }
        return sb.toString()
    }

    private fun isIdentChar(c: Char) = c.isLetterOrDigit() || c == '_' || c == '$'

    // ---- Note object discovery ----

    private fun findNoteObject(root: JSONObject): JSONObject? {
        val seen = HashSet<String>()

        // 1. note.noteDetailMap[*].note
        root.optJSONObject("note")?.let { nr ->
            nr.optJSONObject("noteDetailMap")?.let { map ->
                map.keys().forEach { map.optJSONObject(it)?.optJSONObject("note")?.let { n ->
                    if (seen.add(id(n))) return n
                }}
            }
            nr.optJSONObject("feed")?.optJSONArray("items")?.let { items ->
                for (i in 0 until items.length()) items.optJSONObject(i)?.let { if (seen.add(id(it))) return it }
            }
            if (isLikelyNote(nr) && seen.add(id(nr))) return nr
        }

        // 2. feed.items[*]
        root.optJSONObject("feed")?.optJSONArray("items")?.let { items ->
            for (i in 0 until items.length()) items.optJSONObject(i)?.let { if (seen.add(id(it))) return it }
        }

        // 3. noteData.data.noteData
        root.optJSONObject("noteData")?.optJSONObject("data")?.let { d ->
            d.optJSONObject("noteData") ?: d.optJSONObject("note")
        }?.let { if (seen.add(id(it))) return it }

        // 4. Deep scan for note-like objects
        val stack = ArrayDeque<Any>()
        stack.push(root)
        var visited = 0
        while (stack.isNotEmpty() && visited < 50000) {
            val cur = stack.pop(); visited++
            when (cur) {
                is JSONObject -> {
                    cur.optJSONObject("note")?.let { stack.push(it) }
                    if (isLikelyNote(cur) && seen.add(id(cur))) return cur
                    cur.keys().forEach { (cur.opt(it) as? Any)?.let { v -> if (v is JSONObject || v is JSONArray) stack.push(v) } }
                }
                is JSONArray -> {
                    for (i in 0 until cur.length()) {
                        (cur.opt(i) as? Any)?.let { v -> if (v is JSONObject || v is JSONArray) stack.push(v) }
                    }
                }
            }
        }
        return null
    }

    private fun isLikelyNote(obj: JSONObject): Boolean =
        obj.has("imageList") || obj.has("images") || obj.has("video") || obj.has("title")

    private fun id(obj: JSONObject): String =
        obj.optString("noteId", "").ifEmpty { obj.optString("id", "") }.ifEmpty { obj.hashCode().toString() }

    // ---- CDN transform ----

    private fun transformCdnUrl(url: String): String {
        if ("xhscdn.com" !in url) return url
        val parts = url.split("/")
        if (parts.size < 6) return url
        val token = parts.drop(5).joinToString("/")
            .substringBefore("!").substringBefore("?")
        return "https://ci.xiaohongshu.com/$token"
    }

    companion object {
        // Mobile UA for page parsing
        private const val XHS_PARSE_UA = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Mobile Safari/537.36 xiaohongshu"
        // Desktop UA for file downloads (CDN accepts this, rejects mobile UA for video)
        private const val XHS_DOWNLOAD_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/91.0.4472.124 Safari/537.36"
    }
}
