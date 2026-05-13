package com.douyin.extractor.data.remote

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.WebView
import android.webkit.WebViewClient
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

@Singleton
class DouyinWebViewHelper @Inject constructor(
    @ApplicationContext private val appContext: Context,
) {
    suspend fun sniffMediaUrls(noteId: String): List<String> = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            var resumed = false
            val captured = ConcurrentHashMap.newKeySet<String>()

            val webView = WebView(appContext).apply {
                layout(0, 0, 1920, 1080)
                measure(1920, 1080)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.loadsImagesAutomatically = true
                settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                settings.userAgentString = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36"
            }

            webView.addJavascriptInterface(object {
                @android.webkit.JavascriptInterface
                fun onResult(json: String) {
                    if (resumed) return
                    Log.w(TAG, "BRIDGE: ${json.take(400)}")
                    try {
                        val obj = org.json.JSONObject(json)
                        val arr = obj.optJSONArray("u")
                        if (arr != null) for (i in 0 until arr.length()) captured.add(arr.getString(i))
                        Log.w(TAG, "BRIDGE captured: ${captured.size}, status=${obj.optInt("s")}")
                    } catch (_: Exception) {}
                }
            }, "DyBridge")

            val handler = Handler(Looper.getMainLooper())
            var apiSent = false

            webView.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    if (!apiSent && url != null && !url.startsWith("data:") && !url.startsWith("snssdk")) {
                        apiSent = true
                        Log.w(TAG, "PAGE READY")
                        view?.evaluateJavascript("""
fetch('https://www.douyin.com/aweme/v1/web/aweme/detail/?aweme_id=$noteId&device_platform=webapp&aid=6383')
    .then(function(r){return r.text()})
    .then(function(txt){
        var m=txt.match(/https?:\\/\\/[^"'\\s<>]*?douyinvod[^"'\\s<>]*?\\.mp4[^"'\\s<>]*/gi)||[];
        DyBridge.onResult(JSON.stringify({s:200,l:txt.length,u:m}));
    })
    .catch(function(e){DyBridge.onResult(JSON.stringify({error:e.message}));});
                        """.trimIndent()) { Log.w(TAG, "FETCH sent") }
                    }
                }
            }

            Log.w(TAG, "=== LOAD: $noteId ===")
            webView.loadUrl("https://www.douyin.com/note/$noteId")

            handler.postDelayed({
                if (resumed) return@postDelayed
                resumed = true
                Log.w(TAG, "=== DONE: captured=${captured.size} ===")
                webView.stopLoading(); webView.destroy()
                cont.resume(captured.toList())
            }, 20_000)

            cont.invokeOnCancellation {
                if (!resumed) { resumed = true; webView.stopLoading(); webView.destroy() }
            }
        }
    }

    /**
     * Load douyin.com/note/$noteId in a hidden WebView and extract animated MP4 URLs
     * from the page HTML. WebView has full browser context + cookies that OkHttp lacks.
     */
    suspend fun fetchAnimatedMp4Urls(noteId: String): Map<Int, String> = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            var resumed = false
            val result = mutableMapOf<Int, String>()

            val webView = WebView(appContext).apply {
                layout(0, 0, 1920, 1080)
                measure(1920, 1080)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.loadsImagesAutomatically = false
                settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                settings.userAgentString = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36"
            }

            val handler = Handler(Looper.getMainLooper())

            webView.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    if (resumed || url == null || url.startsWith("data:")) return
                    resumed = true
                    Log.d(TAG, "fetchAnimated: page loaded")
                    handler.removeCallbacksAndMessages(null)

                    view?.evaluateJavascript(
                        "(function(){return document.documentElement.outerHTML;})();"
                    ) { raw ->
                        // evaluateJavascript returns JSON-encoded value — decode first
                        val html = try {
                            if (raw != null && raw != "null") {
                                org.json.JSONTokener(raw).nextValue().toString()
                            } else ""
                        } catch (_: Exception) { raw ?: "" }

                        val hasVod = "douyinvod" in html
                        val hasMp4 = "video_mp4" in html
                        Log.d(TAG, "fetchAnimated: htmlLen=${html.length}, hasVod=$hasVod, hasMp4=$hasMp4")

                        if (hasVod) {
                            val idx = html.indexOf("douyinvod")
                            val s = maxOf(0, idx - 30)
                            val e = minOf(html.length, idx + 200)
                            Log.d(TAG, "fetchAnimated: ctx=${html.substring(s, e)}")
                        }

                        val urls = if (html.length > 100_000 && hasVod) {
                            parseMp4UrlsFromHtml(html)
                        } else {
                            Log.w(TAG, "fetchAnimated: HTML too small (${html.length}B) or no vods")
                            emptyMap()
                        }
                        Log.d(TAG, "fetchAnimated: extracted ${urls.size} animated MP4s")
                        webView.stopLoading(); webView.destroy()
                        cont.resume(urls)
                    }
                }
            }

            Log.d(TAG, "fetchAnimated: loading note/$noteId")
            webView.loadUrl("https://www.douyin.com/note/$noteId")

            handler.postDelayed({
                if (resumed) return@postDelayed
                resumed = true
                Log.w(TAG, "fetchAnimated: timeout")
                webView.stopLoading(); webView.destroy()
                cont.resume(emptyMap())
            }, 15_000)

            cont.invokeOnCancellation {
                if (!resumed) { resumed = true; webView.stopLoading(); webView.destroy() }
            }
        }
    }

    private fun parseMp4UrlsFromHtml(html: String): Map<Int, String> {
        val mp4Pattern = Regex("""https?://[^"\s<>]*?douyinvod[^"\s<>]*?video_mp4[^"\s<>]*""")
        val rawUrls = mp4Pattern.findAll(html).map { it.value }.toList()

        val pathPattern = Regex("""/tos/([^?]+)""")
        val brPattern = Regex("""br=(\d+)""")
        val bestByPath = mutableMapOf<String, Pair<String, Int>>()

        for (url in rawUrls) {
            val decoded = url.replace("\\u0026", "&")
            val path = pathPattern.find(decoded)?.groupValues?.get(1) ?: continue
            val br = brPattern.find(decoded)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            if (path !in bestByPath || br > bestByPath[path]!!.second) {
                bestByPath[path] = Pair(decoded, br)
            }
        }

        return bestByPath.values.map { it.first }
            .mapIndexed { i, url -> i to url }
            .toMap()
    }

    companion object { private const val TAG = "DouyinWV" }
}
