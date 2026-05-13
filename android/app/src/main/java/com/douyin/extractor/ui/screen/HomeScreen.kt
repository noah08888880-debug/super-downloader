package com.douyin.extractor.ui.screen

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.douyin.extractor.domain.model.DownloadState
import com.douyin.extractor.domain.model.WorkflowStep
import com.douyin.extractor.ui.NavigationCoordinator
import com.douyin.extractor.ui.components.DownloadProgressBar
import com.douyin.extractor.ui.components.ErrorBanner
import com.douyin.extractor.ui.components.GalleryPreviewSection
import com.douyin.extractor.ui.components.LinkInputField
import com.douyin.extractor.ui.components.PlatformBadge
import com.douyin.extractor.ui.components.StepIndicator
import com.douyin.extractor.ui.components.TranscriptViewer
import com.douyin.extractor.ui.components.VideoInfoCard

@Composable
fun HomeScreen(
    viewModel: HomeViewModel = hiltViewModel(),
    coordinator: NavigationCoordinator? = null,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Handle history item reopen
    LaunchedEffect(Unit) {
        val url = coordinator?.consumePending()
        if (!url.isNullOrBlank()) {
            viewModel.loadShareUrlAndParse(url)
        }
    }

    // Toast handling
    LaunchedEffect(uiState.toastMessage) {
        uiState.toastMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearToast()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Title row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "超级下载器",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            // 批量模式 pill 开关
            Surface(
                onClick = { viewModel.toggleBatchMode() },
                shape = RoundedCornerShape(20.dp),
                color = if (uiState.isBatchMode)
                    MaterialTheme.colorScheme.secondaryContainer
                else
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                border = if (uiState.isBatchMode)
                    BorderStroke(1.dp, MaterialTheme.colorScheme.secondary)
                else
                    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (uiState.isBatchMode) "📋 批量" else "📋 批量",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (uiState.isBatchMode) FontWeight.Bold else FontWeight.Normal,
                        color = if (uiState.isBatchMode)
                            MaterialTheme.colorScheme.secondary
                        else
                            MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Link input
        LinkInputField(
            value = uiState.shareUrl,
            onValueChange = { viewModel.setShareUrl(it) },
            enabled = !uiState.isLoading,
        )

        // Action buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = {
                    viewModel.setShareUrl("")
                    viewModel.resetState()
                },
                enabled = !uiState.isLoading,
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Outlined.Clear, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("清除")
            }

            Button(
                onClick = {
                    if (uiState.isBatchMode) viewModel.parseBatchLinks()
                    else viewModel.parseVideoInfo()
                },
                enabled = !uiState.isLoading && uiState.shareUrl.isNotBlank(),
                modifier = Modifier.weight(1f),
            ) {
                if (uiState.currentStep == WorkflowStep.PARSING || uiState.batchParsing) {
                    CircularProgressIndicator(
                        modifier = Modifier.height(18.dp).width(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(if (uiState.isBatchMode) "批量解析" else "解析")
            }
        }

        // 批量解析进度
        if (uiState.batchParsing && uiState.batchParsingProgress != null) {
            val (current, total) = uiState.batchParsingProgress!!
            val elapsed = System.currentTimeMillis() - uiState.batchParsingStartMs
            val eta = if (current > 0) (elapsed * (total - current)) / current else 0L

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "正在解析 $current/$total",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            buildString {
                                append("已耗时 ")
                                val secs = elapsed / 1000
                                if (secs < 60) append("${secs}s")
                                else append("${secs / 60}m${secs % 60}s")
                                if (current > 0 && current < total) {
                                    append(" · 预计剩余 ")
                                    val etaSecs = eta / 1000
                                    if (etaSecs < 60) append("${etaSecs}s")
                                    else append("${etaSecs / 60}m${etaSecs % 60}s")
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = current.toFloat() / total,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // 批量解析结果
        if (uiState.batchResults.isNotEmpty()) {
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.padding(12.dp)) {
                    // 主标题行
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "解析结果 · ${uiState.batchResults.count { it.info != null }}/${uiState.batchResults.size}",
                            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { viewModel.toggleBatchSelectAll() }) {
                            Text("全选", style = MaterialTheme.typography.labelMedium)
                        }
                        TextButton(onClick = { viewModel.clearBatchResults() }) {
                            Text("清除", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                        }
                    }

                    // 动图嗅探进度
                    if (uiState.batchAnimatedFetching) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "正在检测动图...",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    // ---- 图集区块 ----
                    val galleryIndices = uiState.batchGalleries
                    if (galleryIndices.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        // 可点击标题行
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.toggleBatchGalleryExpanded() }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (uiState.batchGalleryExpanded)
                                    Icons.Outlined.KeyboardArrowDown
                                else
                                    Icons.Outlined.KeyboardArrowRight,
                                contentDescription = if (uiState.batchGalleryExpanded) "收起" else "展开",
                                modifier = Modifier.size(20.dp),
                                tint = Color(0xFFC62828),
                            )
                            Spacer(Modifier.width(2.dp))
                            Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFFFCE4EC)) {
                                Text(
                                    "🖼 图集 · ${galleryIndices.size}",
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFC62828),
                                )
                            }
                            if (uiState.batchAnimatedCount > 0) {
                                Spacer(Modifier.width(6.dp))
                                Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFFE8F5E9)) {
                                    Text(
                                        "含动图×${uiState.batchAnimatedCount}",
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF2E7D32),
                                    )
                                }
                            }
                            Spacer(Modifier.weight(1f))
                            // 收起态时也显示动图/静态切换
                            if (uiState.batchGalleryExpanded) {
                                Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                                    val animCount = uiState.batchAnimatedCount
                                    Surface(
                                        onClick = { if (uiState.batchAnimatedMode) viewModel.toggleBatchAnimatedMode() },
                                        shape = RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp),
                                        color = if (!uiState.batchAnimatedMode)
                                            MaterialTheme.colorScheme.primaryContainer
                                        else
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        border = BorderStroke(1.dp, if (!uiState.batchAnimatedMode)
                                            MaterialTheme.colorScheme.primary
                                        else
                                            MaterialTheme.colorScheme.outlineVariant),
                                    ) {
                                        Text(
                                            text = "🖼 静态",
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (!uiState.batchAnimatedMode) FontWeight.Bold else FontWeight.Normal,
                                            color = if (!uiState.batchAnimatedMode)
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            else
                                                MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Surface(
                                        onClick = {
                                            if (!uiState.batchAnimatedMode && animCount > 0)
                                                viewModel.toggleBatchAnimatedMode()
                                        },
                                        shape = RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp),
                                        color = if (uiState.batchAnimatedMode)
                                            MaterialTheme.colorScheme.tertiaryContainer
                                        else
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        border = BorderStroke(1.dp, if (uiState.batchAnimatedMode)
                                            MaterialTheme.colorScheme.tertiary
                                        else
                                            MaterialTheme.colorScheme.outlineVariant),
                                    ) {
                                        Text(
                                            text = if (animCount > 0) "🎬 动图" else "🎬 无动图",
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (uiState.batchAnimatedMode) FontWeight.Bold else FontWeight.Normal,
                                            color = if (uiState.batchAnimatedMode)
                                                MaterialTheme.colorScheme.onTertiaryContainer
                                            else
                                                MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                        // 展开时显示图集列表
                        AnimatedVisibility(
                            visible = uiState.batchGalleryExpanded,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically(),
                        ) {
                            Column {
                                Spacer(Modifier.height(4.dp))
                                galleryIndices.forEach { idx ->
                                    val item = uiState.batchResults[idx]
                                    BatchResultItem(idx = idx, item = item, viewModel = viewModel)
                                }
                            }
                        }
                    }

                    // ---- 视频区块 ----
                    val videoIndices = uiState.batchVideos
                    if (videoIndices.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.toggleBatchVideoExpanded() }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (uiState.batchVideoExpanded)
                                    Icons.Outlined.KeyboardArrowDown
                                else
                                    Icons.Outlined.KeyboardArrowRight,
                                contentDescription = if (uiState.batchVideoExpanded) "收起" else "展开",
                                modifier = Modifier.size(20.dp),
                                tint = Color(0xFF1565C0),
                            )
                            Spacer(Modifier.width(2.dp))
                            Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFFE3F2FD)) {
                                Text(
                                    "📹 视频 · ${videoIndices.size}",
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1565C0),
                                )
                            }
                        }
                        AnimatedVisibility(
                            visible = uiState.batchVideoExpanded,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically(),
                        ) {
                            Column {
                                Spacer(Modifier.height(4.dp))
                                videoIndices.forEach { idx ->
                                    val item = uiState.batchResults[idx]
                                    BatchResultItem(idx = idx, item = item, viewModel = viewModel)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = { viewModel.downloadBatchSelected() },
                        enabled = uiState.batchResults.any { it.selected && it.info != null },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    ) {
                        val count = uiState.batchResults.count { it.selected && it.info != null }
                        Text("下载选中 ($count)")
                    }
                }
            }
        }

        // Download and extract buttons — shown after successful parse
        if (uiState.videoInfo != null) {
            val isGallery = uiState.videoInfo?.contentType == "gallery"

            // Gallery online preview with selection
            if (isGallery && uiState.videoInfo!!.imageUrls.isNotEmpty()
                && uiState.currentStep != WorkflowStep.DOWNLOADING_IMAGES
            ) {
                GalleryPreviewSection(
                    imageUrls = uiState.videoInfo!!.imageUrls,
                    title = uiState.videoInfo!!.title,
                    selectedIndices = uiState.selectedImageIndices,
                    isLoading = uiState.isLoading,
                    animatedIndices = uiState.videoInfo!!.animatedImageVideoUrls.keys,
                    animatedUrls = uiState.videoInfo!!.animatedImageVideoUrls,
                    imageMode = uiState.imageMode,
                    onSetImageMode = { viewModel.setImageMode(it) },
                    onToggleSelection = { viewModel.toggleImageSelection(it) },
                    onDownloadSelected = { viewModel.downloadSelectedImages() },
                    onCopySelectedLinks = {
                        val info = uiState.videoInfo ?: return@GalleryPreviewSection
                        val urls = uiState.selectedImageIndices.mapNotNull { idx ->
                            if (uiState.imageMode != "picture") info.animatedImageVideoUrls[idx] ?: info.imageUrls.getOrNull(idx)
                            else info.imageUrls.getOrNull(idx)
                        }
                        if (urls.isNotEmpty()) {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("urls", urls.joinToString("\n")))
                            viewModel.copySelectedLinks()
                        }
                    },
                )
            }

            // Gallery progress (only during download)
            if (isGallery && uiState.currentStep == WorkflowStep.DOWNLOADING_IMAGES
                && uiState.galleryProgress != null
            ) {
                val (current, total) = uiState.galleryProgress!!
                DownloadProgressBar(
                    progress = current.toFloat() / total,
                    downloadedMb = current.toFloat(),
                    totalMb = total.toFloat(),
                    label = "下载图集: $current/$total",
                )
            }

            // Animated GIF detection progress (background WebView sniffing)
            val animStatus = uiState.animatedStatus
            if (isGallery && animStatus != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    if (animStatus == "fetching") {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "正在检测动图...",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else if (animStatus.startsWith("found:")) {
                        val count = animStatus.removePrefix("found:")
                        Icon(
                            Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "已检测到 $count 个动图",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else if (animStatus == "none") {
                        Text(
                            "未检测到动图",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        if (isGallery) viewModel.downloadGallery()
                        else viewModel.downloadVideo()
                    },
                    enabled = !uiState.isLoading,
                    modifier = Modifier.weight(1f),
                ) {
                    if (uiState.isLoading && (uiState.currentStep == WorkflowStep.DOWNLOADING
                            || uiState.currentStep == WorkflowStep.DOWNLOADING_IMAGES)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.height(18.dp).width(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    val galleryLabel = when (uiState.imageMode) {
                        "animated" -> "下载动图"; else -> "下载图集"
                    }
                    Text(if (isGallery) galleryLabel else "下载视频")
                }

                // Extract transcript for all video types
                if (!isGallery) {
                    Button(
                        onClick = { viewModel.extractTranscript() },
                        enabled = !uiState.isLoading,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                        ),
                    ) {
                        if (uiState.isLoading && uiState.currentStep != WorkflowStep.PARSING
                            && uiState.currentStep != WorkflowStep.DOWNLOADING
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.height(18.dp).width(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Text("提取文案")
                    }
                }
            }

            // Copy title + Export TXT row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        val info = uiState.videoInfo!!
                        val selected = uiState.selectedImageIndices
                        val text = buildString {
                            appendLine(info.title)
                            appendLine()
                            appendLine("平台: ${info.platform}")
                            appendLine("类型: ${if (info.contentType == "gallery") "图集" else "视频"}")
                            appendLine("ID: ${info.videoId}")
                            if (info.description != null) {
                                appendLine()
                                appendLine("正文:")
                                appendLine(info.description)
                            }
                            if (info.contentType == "gallery") {
                                val isAnim = uiState.imageMode != "picture"
                                val typeLabel = if (isAnim) "动图" else "图片"
                                appendLine("${typeLabel}数: ${info.imageUrls.size} 张")
                                val urls = if (selected.isEmpty()) {
                                    info.imageUrls.mapIndexed { idx, url ->
                                        if (isAnim) info.animatedImageVideoUrls[idx] ?: url else url
                                    }
                                } else {
                                    selected.mapNotNull { idx ->
                                        if (isAnim) info.animatedImageVideoUrls[idx] ?: info.imageUrls.getOrNull(idx)
                                        else info.imageUrls.getOrNull(idx)
                                    }
                                }
                                urls.forEachIndexed { i, url ->
                                    appendLine("链接${i + 1}: $url")
                                }
                            } else {
                                if (info.videoQuality != null && info.videoQuality != "default")
                                    appendLine("画质: ${info.videoQuality}")
                                appendLine("下载链接: ${info.url}")
                            }
                            if (info.coverUrl != null) appendLine("封面: ${info.coverUrl}")
                        }
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("detail", text))
                        viewModel.copyTitle()
                    },
                    enabled = !uiState.isLoading,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("复制详情")
                }

                OutlinedButton(
                    onClick = { viewModel.saveTitleAsText() },
                    enabled = !uiState.isLoading,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("导出TXT")
                }
            }

        }

        // Step indicator during extraction (video only, not for galleries)
        if (uiState.currentStep != WorkflowStep.IDLE && uiState.currentStep != WorkflowStep.ERROR
            && uiState.videoInfo?.contentType != "gallery"
        ) {
            StepIndicator(
                currentStep = uiState.currentStep,
                isSegmentMode = uiState.totalSegments > 1,
                segmentIndex = uiState.segmentIndex,
                totalSegments = uiState.totalSegments,
            )
        }

        // Download progress
        when (val ds = uiState.downloadState) {
            is DownloadState.InProgress -> {
                DownloadProgressBar(
                    progress = ds.progress,
                    downloadedMb = ds.downloadedMb,
                    totalMb = ds.totalMb,
                )
            }
            else -> {}
        }

        // Gallery download completion card
        if (uiState.currentStep == WorkflowStep.COMPLETE && uiState.galleryDir != null) {
            val path = uiState.galleryDir!!
            val imageCount = uiState.videoInfo?.imageUrls?.size ?: 0
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                ),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "图集下载完成!",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "共 $imageCount 张图片",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "保存至: $path",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "打开手机图库即可查看",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("path", path))
                            Toast.makeText(context, "已复制路径", Toast.LENGTH_SHORT).show()
                        },
                    ) {
                        Icon(Icons.Outlined.FolderOpen, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("复制保存路径")
                    }
                }
            }
        }

        // Error banner
        uiState.error?.let { error ->
            ErrorBanner(
                message = error,
                onDismiss = { viewModel.clearError() },
            )
        }

        // Video info
        uiState.videoInfo?.let { info ->
            VideoInfoCard(videoInfo = info)
        }

        // Loading indicator for parse (inline in button) and for other steps
        if (uiState.isLoading && uiState.currentStep == WorkflowStep.PARSING) {
            // Already shown in button
        }

        // Transcript
        uiState.transcript?.let { text ->
            TranscriptViewer(
                text = text,
                onCopy = {
                    Toast.makeText(context, "已复制到剪贴板", Toast.LENGTH_SHORT).show()
                },
                onSaveMarkdown = { viewModel.saveTranscriptToPublicDir() },
            )
        }

    }
}

@Composable
private fun FeaturePill(text: String) {
    androidx.compose.material3.Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

@Composable
private fun BatchResultItem(idx: Int, item: BatchItem, viewModel: HomeViewModel) {
    val info = item.info
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Checkbox(
            checked = item.selected,
            onCheckedChange = { viewModel.toggleBatchSelection(idx) },
            modifier = Modifier.padding(top = 2.dp),
        )
        if (info?.coverUrl != null) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(info.coverUrl).crossfade(true).size(120).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)),
            )
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            if (info != null) {
                Text(info.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 2)
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = RoundedCornerShape(4.dp), color = when(info.platform) {
                        "douyin" -> Color(0xFF111111); "xhs" -> Color(0xFFFF2442); else -> Color(0xFFFB7299)
                    }) {
                        Text(info.platform.uppercase(), modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(info.contentType.let { if (it == "gallery") "图集" else "视频" }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (info.videoQuality != null) {
                        Spacer(Modifier.width(6.dp))
                        Text(info.videoQuality, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (info.animatedImageVideoUrls.isNotEmpty()) {
                        Spacer(Modifier.width(6.dp))
                        Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFFE8F5E9)) {
                            Text("动图×${info.animatedImageVideoUrls.size}", modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                style = MaterialTheme.typography.labelSmall, color = Color(0xFF2E7D32), fontWeight = FontWeight.Bold)
                        }
                    }
                }
                if (!info.description.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(info.description.take(60) + if (info.description.length > 60) "…" else "",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                }
            } else {
                Text(item.link.take(60) + "…", style = MaterialTheme.typography.bodySmall, maxLines = 1)
                Text(item.error ?: "解析失败", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
