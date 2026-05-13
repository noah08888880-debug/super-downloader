package com.douyin.extractor.data.remote

import android.content.Context
import android.os.Build
import android.util.Log
import com.douyin.extractor.domain.model.VideoInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PythonRunner @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    companion object {
        private const val TAG = "PythonRunner"
        private const val PYTHON_DIR = "python_runtime"
        private const val TIMEOUT_SEC = 20L
    }

    private val pythonDir: File
        get() = File(context.filesDir, PYTHON_DIR)

    private val pythonBin: File
        get() = File(pythonDir, "python3")

    private var isReady = false

    fun initialize(): Boolean {
        if (isReady) return true
        return try {
            val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
            val assetPrefix = "python/$abi"

            val assets = context.assets
            val pythonEntry = "$assetPrefix/${if (isEmulator()) "x86_64" else abi}/python3"

            if (assets.list(pythonDir.absolutePath) != null) {
                Log.d(TAG, "Extracting Python from assets...")
                pythonDir.mkdirs()
                extractFromAssets(assets, pythonEntry, pythonBin)
                pythonBin.setExecutable(true)
            }

            isReady = pythonBin.exists() && pythonBin.canExecute()
            Log.d(TAG, "Python ready: $isReady")
            isReady
        } catch (e: Exception) {
            Log.w(TAG, "Python init failed: ${e.message}")
            false
        }
    }

    private fun isEmulator() =
        Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish")

    private fun extractFromAssets(assets: android.content.res.AssetManager, assetPath: String, dest: File) {
        try {
            assets.open(assetPath).use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Asset $assetPath not found, skipping")
        }
    }

    suspend fun extract(shareText: String): VideoInfo? = withContext(Dispatchers.IO) {
        if (!isReady && !initialize()) {
            Log.w(TAG, "Python not available, using Kotlin fallback")
            return@withContext kotlinFallback(shareText)
        }

        // Write the Python script from assets to disk
        val scriptFile = File(pythonDir, "douyin_api.py")
        if (!scriptFile.exists()) {
            try {
                context.assets.open("douyin_api.py").use { input ->
                    FileOutputStream(scriptFile).use { output ->
                        input.copyTo(output)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Script not in assets, using embedded")
                scriptFile.writeText(EMBEDDED_DOUYIN_API)
            }
        }

        try {
            val env = mutableMapOf(
                "PYTHONHOME" to pythonDir.absolutePath,
                "PYTHONPATH" to "${pythonDir.absolutePath}/stdlib:${pythonDir.absolutePath}/site-packages",
                "HOME" to pythonDir.absolutePath,
            )

            val pb = ProcessBuilder(
                pythonBin.absolutePath,
                scriptFile.absolutePath,
                shareText,
            )
                .directory(pythonDir)
                .redirectErrorStream(true)

            pb.environment().putAll(env)

            val process = pb.start()
            val output = process.inputStream.bufferedReader().readText()
            val exited = process.waitFor(TIMEOUT_SEC, TimeUnit.SECONDS)

            if (!exited) {
                process.destroyForcibly()
                Log.w(TAG, "Python timeout")
                return@withContext kotlinFallback(shareText)
            }

            Log.d(TAG, "Python output: ${output.take(300)}")
            parsePythonResult(output)
        } catch (e: Exception) {
            Log.e(TAG, "Python execution failed", e)
            kotlinFallback(shareText)
        }
    }

    private fun parsePythonResult(jsonStr: String): VideoInfo? {
        return try {
            val json = org.json.JSONObject(jsonStr.trim())
            if (json.has("error")) return null

            val title = json.optString("title", "")
            val type = json.optString("type", "video")
            val videoUrl = json.optString("video_url", "")

            val imagesArr = json.optJSONArray("images")
            val animatedObj = json.optJSONObject("animated")

            val imageUrls = mutableListOf<String>()
            if (imagesArr != null)
                for (i in 0 until imagesArr.length()) imageUrls.add(imagesArr.getString(i))

            val animatedUrls = mutableMapOf<Int, String>()
            if (animatedObj != null) {
                val keys = animatedObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    animatedUrls[k.toInt()] = animatedObj.getString(k)
                }
            }

            val desc = json.optString("desc", "").trim().takeIf { it.isNotBlank() }
            VideoInfo(
                url = if (type == "gallery") imageUrls.firstOrNull() ?: videoUrl else videoUrl,
                title = title.ifEmpty { "douyin" },
                videoId = "",
                contentType = if (type == "gallery") "gallery" else "video",
                imageUrls = imageUrls,
                animatedImageVideoUrls = animatedUrls,
                description = desc,
            )
        } catch (e: Exception) { null }
    }

    private fun kotlinFallback(shareText: String): VideoInfo? {
        return try {
            val url = Regex("""https?://\S+""").find(shareText)?.value ?: return null
            val client = okhttp3.OkHttpClient.Builder()
                .followRedirects(true)
                .followSslRedirects(true)
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .build()

            val redirectReq = okhttp3.Request.Builder().url(url)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36")
                .build()
            val redirectResp = client.newCall(redirectReq).execute()
            val finalUrl = redirectResp.request.url.toString()
            redirectResp.close()

            val pathParts = finalUrl.split("?").first().trimEnd('/').split("/")
            val awemeId = pathParts.last()
            val shareType = if (pathParts.size >= 3) pathParts[pathParts.size - 2] else "video"

            val shareUrl = "https://www.iesdouyin.com/share/$shareType/$awemeId/"
            val shareReq = okhttp3.Request.Builder().url(shareUrl)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36")
                .header("sec-ch-ua", "\"Google Chrome\";v=\"131\", \"Chromium\";v=\"131\"")
                .header("sec-ch-ua-mobile", "?0")
                .header("sec-ch-ua-platform", "\"Windows\"")
                .build()
            val shareResp = client.newCall(shareReq).execute()
            val html = shareResp.body?.string() ?: ""
            shareResp.close()

            val routerMatch = Regex(
                """window\._ROUTER_DATA\s*=\s*(.*?)</script>""",
                RegexOption.DOT_MATCHES_ALL
            ).find(html) ?: return null

            val data = org.json.JSONObject(routerMatch.groupValues[1].trim().trimEnd(';'))
            val ld = data.getJSONObject("loaderData")
            var item: org.json.JSONObject? = null
            for (key in ld.keys()) {
                val pd = ld.optJSONObject(key)
                val items = pd?.optJSONObject("videoInfoRes")?.optJSONArray("item_list")
                if (items != null && items.length() > 0) {
                    item = items.getJSONObject(0)
                    break
                }
            }
            if (item == null) return null

            val desc = item.optString("desc", "").ifEmpty { "douyin_$awemeId" }
            val images = item.optJSONArray("images")
            if (images != null) {
                val urls = mutableListOf<String>()
                val animated = mutableMapOf<Int, String>()
                for (i in 0 until images.length()) {
                    val img = images.getJSONObject(i)
                    val ul = img.optJSONArray("url_list")
                    var sel = ""
                    if (ul != null)
                        for (j in 0 until ul.length()) {
                            val u = ul.getString(j)
                            if ("/obj/" !in u) { sel = u; break }
                        }
                    if (sel.isEmpty() && ul != null && ul.length() > 0) sel = ul.getString(0)
                    if (sel.isNotEmpty() && "/obj/" !in sel) {
                        val idx = urls.size; urls.add(sel)
                        val v = img.optJSONObject("video")
                        val pa = v?.optJSONObject("play_addr")?.optJSONArray("url_list")
                        if (pa != null && pa.length() > 0) animated[idx] = pa.getString(0)
                    }
                }
                return VideoInfo(url = urls.firstOrNull() ?: "", title = desc, videoId = awemeId,
                    contentType = "gallery", imageUrls = urls, animatedImageVideoUrls = animated,
                    description = desc)
            }
            val video = item.optJSONObject("video")
            if (video != null) {
                val pa = video.optJSONObject("play_addr")?.optJSONArray("url_list")
                val vu = pa?.getString(0)?.replace("playwm", "play") ?: ""
                return VideoInfo(url = vu, title = desc, videoId = awemeId, description = desc)
            }
            null
        } catch (e: Exception) {
            Log.w(TAG, "Kotlin fallback failed: ${e.message}")
            null
        }
    }

    private val EMBEDDED_DOUYIN_API = """
import re, json, sys
import http.client
from urllib.parse import urlparse

HEADERS = {
    "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36",
}

def get_page(url):
    parsed = urlparse(url)
    conn = http.client.HTTPSConnection(parsed.netloc, timeout=10)
    conn.request("GET", parsed.path + ("?" + parsed.query if parsed.query else ""), headers=HEADERS)
    resp = conn.getresponse()
    body = resp.read().decode('utf-8', errors='ignore')
    return body, resp.status

def get_redirect(url):
    parsed = urlparse(url)
    conn = http.client.HTTPSConnection(parsed.netloc, timeout=10)
    conn.request("GET", parsed.path, headers=HEADERS)
    resp = conn.getresponse()
    resp.read()
    return resp.getheader('Location', url)

def resolve_url(short_url):
    return get_redirect(short_url)

def extract_from_html(html):
    match = re.search(r'window\._ROUTER_DATA\s*=\s*(.*?)</script>', html, re.DOTALL)
    if not match:
        return None
    data = json.loads(match.group(1).strip().rstrip(';'))
    ld = data.get("loaderData", {})
    for key in ld:
        pd = ld[key]
        if isinstance(pd, dict) and "videoInfoRes" in pd:
            items = pd["videoInfoRes"].get("item_list", [])
            if items:
                return parse_item(items[0])
    return None

def parse_item(item):
    desc = item.get("desc", "").strip()
    images = item.get("images")
    if images:
        urls = []
        animated = {}
        for i, img in enumerate(images):
            ul = img.get("url_list", [])
            sel = ""
            for u in ul:
                if "/obj/" not in u:
                    sel = u; break
            if not sel and ul:
                sel = ul[0]
            if sel and "/obj/" not in sel:
                idx = len(urls)
                urls.append(sel)
                v = img.get("video")
                if v:
                    pa = v.get("play_addr", {}).get("url_list", [])
                    if pa:
                        animated[str(idx)] = pa[0]
        return {"title": desc, "desc": desc, "type": "gallery", "images": urls, "animated": animated}
    video = item.get("video")
    if video:
        pa = video.get("play_addr", {}).get("url_list", [])
        vu = ""
        if pa:
            vu = pa[0].replace("playwm", "play")
        return {"title": desc, "desc": desc, "type": "video", "video_url": vu}
    return None

def extract(share_text):
    urls = re.findall(r'https?://\S+', share_text)
    if not urls:
        return json.dumps({"error": "No URL found"})
    short_url = urls[0]
    redirect = resolve_url(short_url)
    if not redirect or not redirect.startswith("http"):
        return json.dumps({"error": "Redirect failed"})
    aweme_id = redirect.split("/")[-1].split("?")[0]
    parsed = urlparse(redirect)
    path_parts = parsed.path.strip("/").split("/")
    share_type = path_parts[1] if len(path_parts) >= 3 else "video"
    share_url = "https://www.iesdouyin.com/share/{}/{}/".format(share_type, aweme_id)
    html, _ = get_page(share_url)
    result = extract_from_html(html)
    if result:
        return json.dumps(result, ensure_ascii=False)
    note_url = "https://www.iesdouyin.com/share/note/{}/".format(aweme_id)
    html2, _ = get_page(note_url)
    result2 = extract_from_html(html2)
    if result2:
        return json.dumps(result2, ensure_ascii=False)
    return json.dumps({"error": "Extraction failed"})

if __name__ == "__main__":
    print(extract(sys.argv[1]))
"""
}
