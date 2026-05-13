package com.douyin.extractor.data.remote

import android.content.Context
import android.util.Log
import android.webkit.WebView
import android.webkit.WebViewClient
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

@Singleton
class DouyinWebViewParser @Inject constructor(
    @ApplicationContext private val appContext: Context,
) {
    companion object { private const val TAG = "DouyinWVParse" }

    suspend fun fetchRouterData(
        videoId: String,
        isNote: Boolean,
    ): org.json.JSONObject? = withContext(Dispatchers.Main) {
        withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine { cont ->
                var resumed = false
                val isNotePath = if (isNote) "note" else "video"
                val shareUrl = "https://www.iesdouyin.com/share/$isNotePath/$videoId"

                val webView = WebView(appContext).apply {
                    layout(0, 0, 1920, 1080); measure(1920, 1080)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.userAgentString = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
                }

                // Client Hints headers to convince douyin we're a real desktop Chrome
                val clientHints = mapOf(
                    "sec-ch-ua" to "\"Google Chrome\";v=\"131\", \"Chromium\";v=\"131\", \"Not_A Brand\";v=\"24\"",
                    "sec-ch-ua-mobile" to "?0",
                    "sec-ch-ua-platform" to "\"Windows\"",
                )

                webView.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (resumed || url?.contains("iesdouyin") != true) return

                        // Step 1: Quick XHR to find _ROUTER_DATA position
                        view?.evaluateJavascript("""
(function(){
    try {
        var x = new XMLHttpRequest();
        x.open('GET', '$shareUrl', false);
        x.send();
        var t = x.responseText;
        var idx = t.indexOf('window._ROUTER_DATA');
        if (idx === -1) return JSON.stringify({status:x.status, has:-1});
        var s = t.indexOf('{', idx);
        if (s === -1) return JSON.stringify({status:x.status, has:idx, nos:true});
        // Extract the JSON object with bracket balancing
        var d = 0, inStr = false, esc = false, q = 0;
        for (var j = s; j < t.length; j++) {
            var c = t.charCodeAt(j);
            if (inStr) {
                if (esc) { esc = false; continue; }
                if (c === 92) { esc = true; continue; }  // backslash
                if (c === q) inStr = false;
                continue;
            }
            if (c === 34 || c === 39) { inStr = true; q = c; continue; }  // " or '
            if (c === 123) d++;
            else if (c === 125) { d--; if (d === 0) return t.substring(s, j+1); }
        }
        return JSON.stringify({status:x.status, has:idx, nc:true});
    } catch(e) { return JSON.stringify({error: e.message}); }
})();
                        """.trimIndent()) { result ->
                            Log.d(TAG, "XHR: ${result?.take(300)}")
                            val r = try {
                                org.json.JSONArray("[$result]").getString(0)
                            } catch (_: Exception) { result?.trim()?.removeSurrounding("\"") ?: "null" }
                            if (r.startsWith("{") && r.length > 100) {
                                try {
                                    val data = org.json.JSONObject(r)
                                    val ld = data.getJSONObject("loaderData")
                                    Log.d(TAG, "loaderData keys: ${ld.keys()}")
                                    val pd = ld.optJSONObject("video_(id)/page")
                                        ?: ld.optJSONObject("note_(id)/page")
                                    Log.d(TAG, "pageData: ${pd != null}")
                                    val il = pd?.optJSONObject("videoInfoRes")?.optJSONArray("item_list")
                                    Log.d(TAG, "itemList: ${il?.length()}")
                                    if (il != null && il.length() > 0) {
                                        resumed = true
                                        Log.d(TAG, "SUCCESS: item_list=${il.length()}")
                                        webView.stopLoading(); webView.destroy()
                                        cont.resume(il.getJSONObject(0))
                                    }
                                } catch (e: Exception) { Log.d(TAG, "Parse err: ${e.message}") }
                            } else { Log.d(TAG, "Bad result: len=${r.length} starts=${r.first()}") }
                        }
                    }
                }

                Log.d(TAG, "Loading: $shareUrl")
                webView.loadUrl(shareUrl, clientHints)

                webView.postDelayed({
                    if (!resumed) {
                        resumed = true
                        webView.stopLoading(); webView.destroy()
                        cont.resume(null)
                    }
                }, 11_000)

                cont.invokeOnCancellation {
                    if (!resumed) { resumed = true; webView.stopLoading(); webView.destroy() }
                }
            }
        } ?: null
    }
}
