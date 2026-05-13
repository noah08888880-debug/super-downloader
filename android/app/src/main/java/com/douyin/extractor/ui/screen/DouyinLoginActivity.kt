package com.douyin.extractor.ui.screen

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.douyin.extractor.data.remote.DouyinApiService
import com.douyin.extractor.ui.theme.DouyinExtractorTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
@OptIn(ExperimentalMaterial3Api::class)
class DouyinLoginActivity : ComponentActivity() {

    @Inject lateinit var douyinApiService: DouyinApiService

    companion object {
        const val EXTRA_PLATFORM = "platform"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val platform = intent.getStringExtra(EXTRA_PLATFORM) ?: "douyin"

        val name = when (platform) { "xhs" -> "小红书"; "bilibili" -> "B站"; else -> "抖音" }
        val loginUrl = when (platform) {
            "xhs" -> "https://creator.xiaohongshu.com/login"
            "bilibili" -> "https://passport.bilibili.com/login"
            else -> "https://sso.douyin.com/login/?service=https://www.douyin.com&type=phone"
        }
        val cookieDomain = when (platform) {
            "xhs" -> "creator.xiaohongshu.com"
            "bilibili" -> "bilibili.com"
            else -> "douyin.com"
        }

        setContent {
            DouyinExtractorTheme {
                var loginDone by remember { mutableStateOf(false) }

                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text("登录$name", fontWeight = FontWeight.Bold) },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                            ),
                        )
                    },
                    bottomBar = {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                if (loginDone) "已登录！Cookie 已保存" else "输入手机号和验证码完成登录",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    if (loginDone) {
                                        // Sync cookies from WebView to OkHttp client
                                        CookieManager.getInstance().flush()
                                        if (platform == "douyin") {
                                            douyinApiService.syncCookiesFromWebView("https://www.douyin.com")
                                            douyinApiService.syncCookiesFromWebView("https://www.iesdouyin.com")
                                        }
                                        setResult(Activity.RESULT_OK)
                                        Toast.makeText(this@DouyinLoginActivity, "登录成功，Cookie 已同步", Toast.LENGTH_SHORT).show()
                                    }
                                    finish()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (loginDone)
                                        MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outline,
                                ),
                            ) { Text(if (loginDone) "完成" else "取消") }
                        }
                    },
                ) { padding ->
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).also { wv ->
                                wv.layoutParams = LinearLayout.LayoutParams(
                                    LinearLayout.LayoutParams.MATCH_PARENT,
                                    LinearLayout.LayoutParams.MATCH_PARENT,
                                )
                                wv.settings.javaScriptEnabled = true
                                wv.settings.domStorageEnabled = true
                                wv.settings.builtInZoomControls = true
                                wv.settings.displayZoomControls = false
                                wv.settings.useWideViewPort = true
                                wv.settings.loadWithOverviewMode = true
                                wv.settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
                                wv.settings.userAgentString = "Mozilla/5.0 (Linux; Android 15; Pixel 9 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.135 Mobile Safari/537.36"

                                // Accept all cookies
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)

                                wv.webViewClient = object : WebViewClient() {
                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        val cookieStr = CookieManager.getInstance().getCookie("https://$cookieDomain") ?: ""
                                        val hasLogin = when (platform) {
                                            "douyin" -> "sessionid" in cookieStr
                                            "xhs" -> "a1" in cookieStr || cookieStr.length > 200
                                            "bilibili" -> "SESSDATA" in cookieStr || "DedeUserID" in cookieStr
                                            else -> cookieStr.length > 200
                                        }
                                        if (hasLogin) {
                                            loginDone = true
                                            // Also hit iesdouyin.com to get cookies for the share domain
                                            if (platform == "douyin") {
                                                view?.loadUrl("https://www.iesdouyin.com/")
                                            }
                                        }
                                    }

                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                    ): Boolean {
                                        val url = request?.url?.toString() ?: return false
                                        // Block deep links
                                        if (url.startsWith("snssdk")) return true
                                        return false
                                    }
                                }

                                // Load douyin mobile login page
                                wv.loadUrl(loginUrl)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().fillMaxHeight().padding(padding),
                    )
                }
            }
        }
    }
}
