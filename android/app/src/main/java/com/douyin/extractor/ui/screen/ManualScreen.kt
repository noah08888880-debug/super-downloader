package com.douyin.extractor.ui.screen

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Api
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DevicesOther
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GifBox
import androidx.compose.material.icons.outlined.Help
import androidx.compose.material.icons.outlined.Login
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TextSnippet
import androidx.compose.material.icons.outlined.TipsAndUpdates
import androidx.compose.material.icons.outlined.Toc
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private data class TocEntry(val title: String, val icon: ImageVector, val tag: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualScreen(onBack: () -> Unit) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showToc by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val sectionPositions = remember { mutableMapOf<String, Int>() }

    val beginnerSections = listOf(
        TocEntry("快速上手", Icons.Outlined.TouchApp, "quickstart"),
        TocEntry("常用操作", Icons.Outlined.TipsAndUpdates, "tips"),
        TocEntry("常见问题", Icons.Outlined.Help, "faq-b"),
    )
    val proSections = listOf(
        TocEntry("平台对比", Icons.Outlined.DevicesOther, "platforms"),
        TocEntry("获取链接", Icons.Outlined.Share, "getlinks"),
        TocEntry("视频下载", Icons.Outlined.Movie, "video"),
        TocEntry("图集下载", Icons.Outlined.PhotoLibrary, "gallery"),
        TocEntry("下载管理", Icons.Outlined.Download, "downloads-mgmt"),
        TocEntry("音频提取", Icons.Outlined.MusicNote, "audio"),
        TocEntry("平台登录", Icons.Outlined.Login, "login"),
        TocEntry("AI 文案提取", Icons.Outlined.Description, "ai"),
        TocEntry("架构与原理", Icons.Outlined.Api, "arch"),
        TocEntry("常见问题", Icons.Outlined.Quiz, "faq-p"),
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("使用手册", fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Outlined.ArrowBack, "返回") } },
                actions = { IconButton(onClick = { showToc = true }) { Icon(Icons.Outlined.Toc, "目录", tint = MaterialTheme.colorScheme.primary) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            val indicator = animateDpAsState(
                targetValue = if (selectedTab == 0) 0.dp else 100.dp,
                label = "indicator"
            )
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface,
                indicator = { tabPositions ->
                    if (selectedTab < tabPositions.size) {
                        TabRowDefaults.SecondaryIndicator(
                            Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                },
            ) {
                listOf("小白版" to Icons.Outlined.EmojiEmotions, "专业版" to Icons.Outlined.Bolt).forEachIndexed { i, (label, icon) ->
                    Tab(selected = selectedTab == i, onClick = { selectedTab = i }, text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(icon, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(label, fontWeight = if (selectedTab == i) FontWeight.Bold else FontWeight.Normal)
                        }
                    })
                }
            }
            Column(modifier = Modifier.fillMaxSize().verticalScroll(scrollState).padding(horizontal = 16.dp).padding(bottom = 32.dp)) {
                Spacer(Modifier.height(8.dp))
                if (selectedTab == 0) BeginnerContent(sectionPositions) else ProContent(sectionPositions)
            }
        }
    }

    if (showToc) {
        val entries = if (selectedTab == 0) beginnerSections else proSections
        ModalBottomSheet(
            onDismissRequest = { showToc = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
                Text(
                    "目录 · ${if (selectedTab == 0) "小白版" else "专业版"}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(16.dp))
                entries.forEach { entry ->
                    Row(modifier = Modifier.fillMaxWidth().clickable {
                        showToc = false
                        scope.launch { sectionPositions[entry.tag]?.let { scrollState.animateScrollTo(it) } }
                    }.padding(vertical = 14.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                            Icon(entry.icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(entry.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

// ============ 小白版 ============

@Composable
private fun BeginnerContent(positions: MutableMap<String, Int>) {
    SectionHeader("快速上手", "三步完成下载", Icons.Outlined.TouchApp) { positions["quickstart"] = it }
    FlowChart(listOf(
        "复制链接" to "在抖音 / 小红书 / B站 App 中找到内容 → 分享 → 复制链接",
        "粘贴解析" to "回到本 App，粘贴到首页输入框，点击「解析」",
        "开始下载" to "解析成功后点击下载，文件自动保存到手机相册",
    ))

    Spacer(Modifier.height(24.dp))
    SectionHeader("常用操作", "快速掌握核心功能", Icons.Outlined.TipsAndUpdates) { positions["tips"] = it }
    TipCard("图集怎么选图片？", "点击「在线预览」展开所有图片，单击选中想要的，再点「下载选中(N)」即可。长按图片可以复制该图片的下载链接。")
    TipCard("动图（Live 图）能下载吗？", "能！抖音和小红书都支持动图检测。解析后自动检测，结果显示 ✓ 已检测到 N 个动图。下载后为 MP4 格式动画。")
    TipCard("图文帖的正文怎么看？", "解析抖音图文/小红书笔记后，正文内容会自动显示在视频信息卡片中，支持展开查看全文。复制详情或导出 TXT 时也会包含正文。")
    TipCard("怎么提取视频里的音频？", "切换到底部「音频」标签页，勾选已下载的视频，点「提取选中音频」即可。提取的音频保存到 Music/DouyinGo 文件夹，打开音乐 App 或文件管理就能看到。")
    TipCard("下载的文件在哪？", "视频保存到 Movies 文件夹，图片保存到 Pictures 文件夹，音频保存到 Music/DouyinGo 文件夹。打开手机自带「相册」或「文件管理」就能看到。")

    Spacer(Modifier.height(24.dp))
    SectionHeader("常见问题", "你可能想问的", Icons.Outlined.Help) { positions["faq-b"] = it }
    FaqCard("下载要钱吗？", "完全免费，不需要注册，不需要付费，无限次使用。")
    FaqCard("视频有水印吗？", "没有。App 自动去除抖音和小红书的水印，下载的是原始高清版本。")
    FaqCard("解析失败怎么办？", "检查链接是否完整复制、手机网络是否正常。如果反复失败，试试在设置里登录对应平台。")
    FaqCard("需要登录吗？", "基本下载不需要登录。登录可提升 B站画质、提升解析成功率。")
    FaqCard("支持哪些平台？", "抖音、小红书、B站 三个平台，粘贴链接后自动识别。")
    FaqCard("怎么批量下载多个链接？", "一次粘贴多个分享链接（每行一个），App 自动识别并并发解析（同时 2 个），解析完成后勾选要下载的，点击「下载选中」即可批量下载。")
}

// ============ 专业版 ============

@Composable
private fun ProContent(positions: MutableMap<String, Int>) {
    // ---- 平台对比 ----
    SectionHeader("平台对比", "三大平台功能一览", Icons.Outlined.DevicesOther) { positions["platforms"] = it }
    PlatformCard("抖音", Icons.Outlined.Movie, Color(0xFF111111), "v.douyin.com", listOf(
        "短视频下载 · 无水印 · 最高 4K",
        "图集 / 图文笔记 · 多图 + 动图检测",
        "正文文案提取 · 图文帖正文自动展示",
        "AI 语音文案 · 视频语音转文字",
        "音频提取 · MediaExtractor 无损转封装",
    ))
    PlatformCard("小红书", Icons.Outlined.Collections, Color(0xFFFF2442), "xhslink.com", listOf(
        "视频下载 · 原画质 · 封面同步",
        "图集下载 · 去水印 + Live 图检测",
        "正文提取 · 笔记正文和标题分开显示",
        "图片原始分辨率 · CDN 转码去水印",
    ))
    PlatformCard("B站", Icons.Outlined.Videocam, Color(0xFFFB7299), "bilibili.com / b23.tv", listOf(
        "DASH 流分离下载 · 视频 + 音频",
        "MediaMuxer 自动无损合并",
        "H.264 / H.265 · 最高 4K",
        "Wbi 签名验证 · 防爬虫 API",
    ))

    ManualTable(
        headers = listOf("功能", "抖音", "小红书", "B站"),
        rows = listOf(
            listOf("视频下载", "✅ 无水印 4K", "✅ 原画质", "✅ DASH 4K"),
            listOf("图集下载", "✅ 多图 + 动图", "✅ 去水印 + Live", "—"),
            listOf("正文提取", "✅ 图文帖 desc", "✅ 笔记 desc", "—"),
            listOf("动图检测", "✅ WebView 嗅探", "✅ 同步读取", "—"),
            listOf("AI 文案", "✅", "—", "—"),
            listOf("音频提取", "✅", "✅", "✅"),
            listOf("需登录", "否", "否", "高画质需"),
        ),
    )

    // ---- 获取链接 ----
    Spacer(Modifier.height(24.dp))
    SectionHeader("获取链接", "各平台分享链接方法", Icons.Outlined.Share) { positions["getlinks"] = it }
    DetailCard("抖音") {
        Bullet("打开抖音 App → 分享 → 复制链接")
        Bullet("支持整段分享文案，App 自动提取链接")
        Notice("短链接格式：v.douyin.com/xxxxx，有效期较长")
    }
    DetailCard("小红书") {
        Bullet("打开小红书 → 右上角 ... → 复制链接")
        Bullet("支持 xhslink.com 短链接和完整链接")
    }
    DetailCard("B站") {
        Bullet("打开哔哩哔哩 → 分享 → 复制链接")
        Bullet("支持 b23.tv 短链接自动展开")
    }
    DetailCard("批量输入") {
        Bullet("一次粘贴多个链接（每行一个或含 &lt;br&gt; 标签）")
        Bullet("App 自动识别所有 http/https 链接并去重")
        Bullet("有界并发解析：同时最多 2 个链接并行，兼顾速度与反爬安全")
        Bullet("解析完成后按「视频」和「图集」分组展示，支持勾选后批量下载")
        Bullet("图集支持「动图模式」切换，动图自动下载为 MP4")
    }

    // ---- 视频下载 ----
    Spacer(Modifier.height(24.dp))
    SectionHeader("视频下载", "无水印，最高画质", Icons.Outlined.Movie) { positions["video"] = it }
    DetailCard("下载流程") {
        FlowChart(listOf(
            "粘贴链接" to "首页输入框粘贴分享链接",
            "解析" to "调用平台 API，提取视频信息",
            "下载" to "任务进入队列，显示进度和速度",
            "保存" to "自动保存到手机相册 Movies 文件夹",
        ))
        Notice("最多同时下载 2 个任务，支持暂停和断点续传")
    }
    DetailCard("画质说明") {
        Bullet("抖音：自动选择 play_addr 中最高码率（bit_rate），可达 4K")
        Bullet("小红书：原画质 consumer.originVideoKey")
        Bullet("B站：DASH 流，分别下载视频轨和音频轨，MediaMuxer 无损合并")
        Bullet("封面图：cover_original_scale > dynamic_cover > cover")
    }

    // ---- 图集下载 ----
    Spacer(Modifier.height(24.dp))
    SectionHeader("图集下载", "批量管理 + 动图检测 + 正文展示", Icons.Outlined.PhotoLibrary) { positions["gallery"] = it }
    DetailCard("操作方式") {
        Bullet("解析图集 → 显示图片数量 →「在线预览」展开网格")
        Bullet("单击选中 / 取消，长按复制链接，支持下载全部或选中图片")
        Bullet("图集/笔记的正文内容自动显示在视频信息卡片中")
        Bullet("支持「复制详情」和「导出 TXT」，完整保存正文 + 链接")
    }
    DetailCard("正文提取") {
        Bullet("抖音图文帖：从 item_list[0].desc 提取正文文案")
        Bullet("小红书笔记：从 note.desc 提取，优先用 displayTitle 做标题")
        Bullet("正文与标题分开存储：标题用于文件名，正文用于展示")
        Bullet("首页信息卡片 → 可展开「正文内容」→ 全文阅读")
        Bullet("复制详情 / 导出 TXT 时正文自动包含在内")
    }
    DetailCard("动图检测（Live 图 / 动态图片）") {
        Bullet("抖音和小红书都支持，无需登录")
        Bullet("解析后自动后台检测，结果在下载按钮上方显示")
        Bullet("检测到动图 → 预览网格显示 ▶ 标记，下载为 MP4")
        ManualTable(
            headers = listOf("", "抖音", "小红书"),
            rows = listOf(
                listOf("数据来源", "douyin.com/note/ JS", "__INITIAL_STATE__"),
                listOf("获取方式", "隐藏 WebView 加载", "解析时同步读取"),
                listOf("检测耗时", "约 3-5 秒", "瞬间（0 秒）"),
                listOf("URL 格式", "douyinvod.com/...mp4", "sns-video-v2.xhscdn.com/stream/...mp4"),
                listOf("需要登录", "否", "否"),
            ),
        )
    }

    // ---- 下载管理 ----
    Spacer(Modifier.height(24.dp))
    SectionHeader("下载管理", "队列管理 + 历史记录", Icons.Outlined.Download) { positions["downloads-mgmt"] = it }
    DetailCard("下载标签页") {
        Bullet("「下载中」：活跃 + 排队任务，进度条、大小、实时速度")
        Bullet("操作：⏸ 暂停 / ✕ 取消 / ▶ 继续")
        Bullet("「已完成」：历史下载，🗑 删除记录（不删文件）")
        Bullet("右上角 🔄 图标 → 历史记录页面")
        Bullet("底部「音频」tab → 视频列表 → 批量提取音频（M4A 格式）")
    }
    DetailCard("历史记录") {
        Bullet("入口：下载管理页右上角 🔄 逆时针箭头")
        Bullet("自动保存每次解析的标题、链接、类型、状态、时间")
        Bullet("点击 → 详情弹窗 → 「重新查看」跳回首页重新解析")
        Bullet("左滑 → 红色删除区域 → 滑到位删除")
        Bullet("多选模式：复选框 → 批量删除或导出")
    }
    DetailCard("历史导出") {
        Bullet("导出 JSON：完整结构化数据 → .json 文件")
        Bullet("导出 TXT：可读文本（含正文）→ .txt 文件")
        Bullet("复制链接：仅标题 + 分享链接 → 剪贴板")
        Bullet("多选模式下只导出 / 复制选中的记录")
    }

    // ---- 音频提取 ----
    Spacer(Modifier.height(24.dp))
    SectionHeader("音频提取", "从已下载视频提取音频轨道", Icons.Outlined.MusicNote) { positions["audio"] = it }
    DetailCard("操作方式") {
        Bullet("进入底部「音频」标签页 → 看到所有已下载的视频")
        Bullet("勾选视频（支持全选、多选）→ 点「提取选中音频」")
        Bullet("自动切换到「提取中」tab，显示提取进度")
        Bullet("提取完成 → 音频出现在 Music/DouyinGo 文件夹，手机音乐 App 可直接播放")
    }
    DetailCard("技术原理") {
        Bullet("Android MediaExtractor 查找视频中的音频轨道（AAC/MP3/Opus）")
        Bullet("MediaMuxer 无损转封装为 M4A，不重新编码，速度极快")
        Bullet("提取完成后额外写入 MediaStore，确保文件管理器可见")
        Bullet("队列管理：最多 1 个并发提取（顺序处理），避免 IO 竞争")
        Bullet("已提取过的视频自动标记「已提取」，重复选择自动跳过")
        Bullet("支持取消提取、删除记录、删除记录+文件（含 MediaStore 清理）")
    }
    DetailCard("支持格式") {
        ManualTable(
            headers = listOf("源视频格式", "音频编码", "输出格式", "提取速度"),
            rows = listOf(
                listOf("MP4 (H.264/H.265)", "AAC", "M4A", "快（纯转封装）"),
                listOf("WebM / MKV", "Opus / Vorbis", "M4A", "快（纯转封装）"),
                listOf("TS / FLV", "AAC / MP3", "M4A", "快（纯转封装）"),
            ),
        )
    }
    DetailCard("注意事项") {
        Bullet("仅支持已下载完成的视频（下载标签页中状态为「已完成」的）")
        Bullet("图集自动过滤，不会出现在提取列表中")
        Bullet("视频无音轨 → 标记「提取失败」，提示「未找到音频轨道」")
        Bullet("重复提取 → 检测已有输出文件，自动跳过")
        Notice("输出位置：Music/DouyinGo/，M4A 格式，大多数音乐播放器可直接播放")
    }

    // ---- 平台登录 ----
    Spacer(Modifier.height(24.dp))
    SectionHeader("平台登录", "Cookie 管理与迁移", Icons.Outlined.Login) { positions["login"] = it }
    DetailCard("登录入口") {
        Bullet("设置 →「平台登录」→ 选择平台 →「登录」")
        Bullet("WebView 打开官方登录页，正常输入账号密码")
        Bullet("检测到 Cookie →「完成」→ 同步到 App")
    }
    DetailCard("登录用途") {
        ManualTable(
            headers = listOf("功能", "未登录", "已登录"),
            rows = listOf(
                listOf("视频下载", "✅", "✅ 更高画质"),
                listOf("图集下载", "✅", "✅"),
                listOf("动图检测", "✅", "✅"),
                listOf("正文提取", "✅", "✅"),
                listOf("AI 文案", "✅（需 API Key）", "✅"),
                listOf("小红书解析", "✅", "✅ 更稳定"),
                listOf("B站画质", "720p", "1080p / 4K"),
            ),
        )
    }
    DetailCard("Cookie 导入 / 导出") {
        Bullet("导出：Cookie → JSON 数组 → 剪贴板")
        Bullet("导入：剪贴板 JSON → CookieManager")
        Bullet("格式：[{\"name\":\"...\", \"value\":\"...\", \"domain\":\".douyin.com\", \"path\":\"/\"}]")
        Bullet("用途：设备间迁移登录状态、备份 Cookie")
    }

    // ---- AI 文案提取 ----
    Spacer(Modifier.height(24.dp))
    SectionHeader("AI 文案提取", "视频语音转文字", Icons.Outlined.Description) { positions["ai"] = it }
    DetailCard("配置 API Key") {
        Bullet("siliconflow.cn 注册 → 获取免费 API Key → App 设置保存")
        Notice("仅需配置一次，Key 安全存储在本地")
    }
    DetailCard("使用步骤") {
        FlowChart(listOf(
            "下载视频" to "下载抖音视频到本地缓存",
            "提取音频" to "MediaExtractor 提取 16kHz 单声道 WAV",
            "AI 识别" to "调用 SenseVoiceSmall 语音转文字",
            "返回文案" to "首页显示，支持复制和 Markdown 导出",
        ))
        Bullet("长音频自动分段（最大 540 秒/段），每段独立识别")
    }
    DetailCard("技术参数") {
        Bullet("模型：FunAudioLLM/SenseVoiceSmall（多语言，高精度）")
        Bullet("音频格式：16kHz 单声道 WAV，MediaExtractor 提取")
        Bullet("分割阈值：3600 秒 或 50MB")
    }

    // ---- 架构与原理 ----
    Spacer(Modifier.height(24.dp))
    SectionHeader("架构与原理", "底层工作机制", Icons.Outlined.Api) { positions["arch"] = it }
    DetailCard("抖音解析链路") {
        Bullet("v.douyin.com → iesdouyin.com → 提取 aweme_id")
        Bullet("多 URL 重试：share/video → douyin/video → share/note → douyin/note")
        Bullet("数据提取：window._ROUTER_DATA → loaderData → videoInfoRes → item_list[0]")
        Bullet("正文提取：item_list[0].desc → description（原始文案，不做文件名转义）")
        Bullet("标题生成：desc 去除非法字符 → title（用于文件名、列表展示）")
        Bullet("iOS Safari UA + Referer 头绕过基础反爬")
        Bullet("PythonRunner 回退：OkHttp + sec-ch-ua 客户端提示头")
    }
    DetailCard("动图检测原理") {
        Bullet("抖音：隐藏 WebView + 桌面 UA 加载 douyin.com/note/ 客户端渲染页面")
        Bullet("evaluateJavascript 取 outerHTML → 正则提取 douyinvod.*video_mp4")
        Bullet("按 /tos/ 路径去重 → 保留最高 br= 码率")
        Bullet("小红书：遍历 imageList → livePhoto=true → stream.h264[0].masterUrl")
        Bullet("无需额外 WebView，解析时同步获取")
    }
    DetailCard("小红书解析链路") {
        Bullet("短链接重定向 → 真实笔记 URL → 提取 note_id")
        Bullet("提取 window.__INITIAL_STATE__ → 深度遍历找 note 对象")
        Bullet("正文：note.desc + displayTitle → title + description 分开存储")
        Bullet("图片 CDN 转码：ci.xiaohongshu.com → 去除水印参数")
        Bullet("视频：consumer.originVideoKey → sns-video-bd.xhscdn.com")
        Bullet("Live 图：imageList.stream.h264[0].masterUrl → sns-video-v2.xhscdn.com")
    }
    DetailCard("B站解析链路") {
        Bullet("链接解析 → b23.tv 短链接展开 → 提取 BV 号")
        Bullet("API 调用 + Wbi 签名验证（防爬）")
        Bullet("DASH 流：video.m4s + audio.m4s → MediaExtractor → MediaMuxer 合并")
        Bullet("音视频同步：分别提取轨道 → 时间戳对齐 → 输出 MP4")
    }

    // ---- FAQ ----
    Spacer(Modifier.height(24.dp))
    SectionHeader("常见问题", "FAQ", Icons.Outlined.Quiz) { positions["faq-p"] = it }
    FaqCard("解析失败，提示「未找到分享链接」？", "确认链接格式：抖音 v.douyin.com、小红书 xhslink.com 或 xiaohongshu.com、B站 bilibili.com 或 b23.tv。复制整段分享文案也可自动提取。")
    FaqCard("动图检测一直显示「检测中」或「未检测到」？", "确认图集确实包含动图。抖音需等 3-5 秒 WebView 加载，超时 15 秒自动完成。小红书瞬间完成。")
    FaqCard("B站下载的视频没有声音？", "B站 DASH 流分离视频和音频，App 自动下载后合并。合并失败检查存储空间。")
    FaqCard("Cookie 导入后还是未登录？", "确保 JSON 格式正确：数组，每个对象含 name/value/domain/path。domain 格式为 .douyin.com。导入后建议重启 App。")
    FaqCard("提取文案要钱吗？", "需要硅基流动 API Key（免费额度）。siliconflow.cn 注册即送，日常够用。")
    FaqCard("App 会有隐私问题吗？", "所有数据保存在手机本地。不上传任何数据到第三方服务器。")
}

// ============ Composable Components ============

@Composable
private fun SectionHeader(title: String, subtitle: String, icon: ImageVector, onPositioned: (Int) -> Unit = {}) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp).onGloballyPositioned { onPositioned(it.positionInRoot().y.toInt()) }) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun FlowChart(steps: List<Pair<String, String>>) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        steps.forEachIndexed { i, (label, desc) ->
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(24.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                    Text("${i + 1}", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (i < steps.size - 1) {
                Box(modifier = Modifier.padding(start = 11.dp).width(2.dp).height(12.dp).background(MaterialTheme.colorScheme.outlineVariant))
            }
        }
    }
}

@Composable
private fun ManualTable(headers: List<String>, rows: List<List<String>>) {
    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), shape = RoundedCornerShape(10.dp), elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)) {
        Column(modifier = Modifier.border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))) {
            Row(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)).padding(horizontal = 10.dp, vertical = 6.dp)) {
                headers.forEachIndexed { i, h ->
                    Text(h, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(if (i == 0) 1.2f else 1f), textAlign = if (i == 0) TextAlign.Start else TextAlign.Center)
                }
            }
            rows.forEachIndexed { ri, row ->
                Row(modifier = Modifier.fillMaxWidth().background(if (ri % 2 == 0) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)).padding(horizontal = 10.dp, vertical = 6.dp)) {
                    row.forEachIndexed { ci, cell ->
                        Text(cell, style = MaterialTheme.typography.bodySmall,
                            color = if (ci == 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(if (ci == 0) 1.2f else 1f), textAlign = if (ci == 0) TextAlign.Start else TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable
private fun TipCard(title: String, desc: String) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = androidx.compose.foundation.BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(modifier = Modifier.padding(14.dp)) {
            Box(Modifier.width(3.dp).height(48.dp).clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.primary))
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun FaqCard(q: String, a: String) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = androidx.compose.foundation.BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 8.dp, vertical = 2.dp)) {
                    Text("Q", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.width(10.dp))
                Text(q, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row {
                Box(Modifier.clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 8.dp, vertical = 2.dp)) {
                    Text("A", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                }
                Spacer(Modifier.width(10.dp))
                Text(a, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PlatformCard(name: String, icon: ImageVector, color: Color, domains: String, features: List<String>) {
    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), shape = RoundedCornerShape(14.dp), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
        Column {
            // 顶部色条
            Box(Modifier.fillMaxWidth().height(4.dp).background(color))
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, null, tint = color, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text(domains, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(8.dp))
                features.forEach { f ->
                    Row(modifier = Modifier.padding(vertical = 1.5.dp)) {
                        Text("•", color = color, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(6.dp))
                        Text(f, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = androidx.compose.foundation.BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun Bullet(text: String) {
    Row(modifier = Modifier.padding(start = 2.dp, top = 3.dp, bottom = 3.dp)) {
        Text("•", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun Notice(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(Icons.Outlined.TipsAndUpdates, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
    }
}
