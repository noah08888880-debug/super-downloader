package com.douyin.extractor.ui.screen

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.webkit.CookieManager
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Login
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

data class PlatformInfo(
    val key: String,
    val name: String,
    val domain: String,
    val loginUrl: String,
    val hint: String,
)

private val platforms = listOf(
    PlatformInfo("douyin", "抖音", "douyin.com",
        "https://sso.douyin.com/login/?service=https://www.douyin.com&type=phone",
        "登录后可提升解析成功率和下载画质"),
    PlatformInfo("xhs", "小红书", "creator.xiaohongshu.com",
        "https://creator.xiaohongshu.com/login",
        "登录后可提升视频/图集下载成功率"),
    PlatformInfo("bilibili", "B站", "bilibili.com",
        "https://passport.bilibili.com/login",
        "登录后可获取更高画质视频"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginHubScreen(onBack: () -> Unit) {
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("平台登录", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Outlined.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Spacer(Modifier.height(8.dp))
            Text(
                "登录后可提升解析和下载成功率",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))

            platforms.forEach { p ->
                PlatformLoginCard(context, p)
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun PlatformLoginCard(context: Context, p: PlatformInfo) {
    val cookieStr = CookieManager.getInstance().getCookie("https://www.${p.domain}") ?: ""
    val isLoggedIn = when (p.key) {
        "douyin" -> "sessionid" in cookieStr
        "xhs" -> "a1" in cookieStr || cookieStr.length > 200
        "bilibili" -> "SESSDATA" in cookieStr || "DedeUserID" in cookieStr
        else -> cookieStr.length > 200
    }
    // force recompose after login activity returns
    var refreshTrigger by rememberSaveable { mutableStateOf(0) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.Login,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        p.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (isLoggedIn) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "已登录",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    } else {
                        Text(
                            p.hint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Button(
                    onClick = {
                        val intent = Intent(context, DouyinLoginActivity::class.java).apply {
                            putExtra(DouyinLoginActivity.EXTRA_PLATFORM, p.key)
                        }
                        context.startActivity(intent)
                    },
                ) {
                    Text(if (isLoggedIn) "重新登录" else "登录")
                }
            }

            // Cookie import/export
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        val cookies = CookieManager.getInstance().getCookie("https://www.${p.domain}") ?: ""
                        if (cookies.isBlank()) {
                            Toast.makeText(context, "没有可导出的 cookie", Toast.LENGTH_SHORT).show()
                        } else {
                            val json = org.json.JSONArray()
                            cookies.split(";").forEach { pair ->
                                val kv = pair.trim().split("=", limit = 2)
                                if (kv.size == 2) json.put(org.json.JSONObject().apply {
                                    put("name", kv[0].trim()); put("value", kv[1].trim())
                                    put("domain", ".${p.domain}"); put("path", "/")
                                })
                            }
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("cookies", json.toString(2)))
                            Toast.makeText(context, "Cookie 已复制到剪贴板", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("导出 Cookie") }
                OutlinedButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = clipboard.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
                        try {
                            val arr = org.json.JSONArray(clip)
                            var count = 0
                            for (i in 0 until arr.length()) {
                                val obj = arr.getJSONObject(i)
                                val name = obj.optString("name")
                                val value = obj.optString("value")
                                val dom = obj.optString("domain", ".${p.domain}")
                                if (name.isNotEmpty() && value.isNotEmpty()) {
                                    CookieManager.getInstance().setCookie(
                                        "https://www.${p.domain}", "$name=$value; Domain=$dom; Path=/"
                                    )
                                    count++
                                }
                            }
                            CookieManager.getInstance().flush()
                            Toast.makeText(context, "已导入 $count 个 cookie", Toast.LENGTH_SHORT).show()
                        } catch (_: Exception) {
                            Toast.makeText(context, "剪贴板内容不是有效的 cookie JSON", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("导入 Cookie") }
            }
        }
    }
}
