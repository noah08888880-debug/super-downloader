package com.douyin.extractor.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.douyin.extractor.domain.model.DownloadStatus
import com.douyin.extractor.domain.model.DownloadTask

@Composable
fun DownloadTaskCard(
    task: DownloadTask,
    onPause: (() -> Unit)? = null,
    onResume: (() -> Unit)? = null,
    onCancel: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
    onDeleteWithFile: (() -> Unit)? = null,
    showCheckbox: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelection: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Title row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showCheckbox) {
                    IconButton(onClick = onToggleSelection ?: {}, modifier = Modifier.size(32.dp)) {
                        Icon(
                            if (isSelected) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                            contentDescription = "选择",
                            modifier = Modifier.size(20.dp),
                            tint = if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                }
                // Status icon
                StatusIcon(status = task.status)
                Spacer(Modifier.width(8.dp))

                // Title
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                // Action buttons
                when (task.status) {
                    DownloadStatus.DOWNLOADING -> {
                        if (onPause != null) {
                            IconButton(onClick = onPause, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    Icons.Filled.Pause,
                                    contentDescription = "暂停",
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        if (onCancel != null) {
                            IconButton(onClick = onCancel, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    Icons.Filled.Cancel,
                                    contentDescription = "取消",
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                    DownloadStatus.PAUSED -> {
                        if (onResume != null) {
                            IconButton(onClick = onResume, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    Icons.Filled.PlayArrow,
                                    contentDescription = "继续",
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        if (onCancel != null) {
                            IconButton(onClick = onCancel, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    Icons.Filled.Cancel,
                                    contentDescription = "取消",
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                    DownloadStatus.QUEUED -> {
                        if (onCancel != null) {
                            IconButton(onClick = onCancel, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    Icons.Filled.Cancel,
                                    contentDescription = "取消",
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                    else -> {
                        if (onRemove != null) {
                            IconButton(onClick = onRemove, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Filled.Delete, contentDescription = "删除记录",
                                    modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.outline)
                            }
                        }
                        if (onDeleteWithFile != null) {
                            IconButton(onClick = onDeleteWithFile, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Filled.DeleteForever, contentDescription = "删除记录和文件",
                                    modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }

            // Size + speed + elapsed time
            if (task.status == DownloadStatus.DOWNLOADING ||
                task.status == DownloadStatus.PAUSED ||
                task.status == DownloadStatus.QUEUED
            ) {
                // Tick every second to keep elapsed time live during merge
                var tick by remember { mutableStateOf(0) }
                LaunchedEffect(task.status) {
                    while (task.status == DownloadStatus.DOWNLOADING ||
                        task.status == DownloadStatus.PAUSED ||
                        task.status == DownloadStatus.QUEUED
                    ) {
                        delay(1000); tick++
                    }
                }
                val isMerging = task.platform == "bilibili" && task.totalSize == 0L
                    && task.downloadedBytes == 0L && task.speedBytesPerSec == 0L
                Column {
                    // Progress bar
                    LinearProgressIndicator(
                        progress = { (task.progress / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(4.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (isMerging) "正在合并音视频..."
                                else "${task.formattedDownloaded} / ${task.formattedSize}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isMerging) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row {
                            if (task.speedBytesPerSec > 0) {
                                Text(
                                    text = "${DownloadTask.formatBytes(task.speedBytesPerSec)}/s",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            if (task.createdTimestamp > 0) {
                                if (task.speedBytesPerSec > 0) {
                                    Spacer(Modifier.width(8.dp))
                                }
                                @Suppress("UNUSED_EXPRESSION") val _t = tick
                                val elapsed = (System.currentTimeMillis() - task.createdTimestamp) / 1000
                                Text(
                                    text = formatElapsed(elapsed),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // Status + metadata for completed/failed tasks
            if (task.isTerminal) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(statusLabel(task.status), style = MaterialTheme.typography.labelSmall,
                                color = if (task.status == DownloadStatus.COMPLETED)
                                    MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                            if (task.platform.isNotBlank()) PlatformBadge(task.platform)
                            if ("gallery" in task.id) Badge("jpg", MaterialTheme.colorScheme.tertiary)
                            else Badge("mp4", MaterialTheme.colorScheme.secondary)
                            if (task.totalSize > 0) Text(
                                if (task.totalSize >= 1000) task.formattedSize else "${task.totalSize}张",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (task.completedTimestamp != null) {
                            val sdf = java.text.SimpleDateFormat("yyyy/MM/dd HH:mm", java.util.Locale.getDefault())
                            Text(sdf.format(java.util.Date(task.completedTimestamp)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline)
                        }
                    }
                    if (task.errorMessage != null) {
                        Spacer(Modifier.height(2.dp))
                        Text(task.errorMessage, style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusIcon(status: DownloadStatus) {
    val icon = @Composable {
        when (status) {
            DownloadStatus.QUEUED -> Icons.Filled.Download
            DownloadStatus.DOWNLOADING -> Icons.Filled.Download
            DownloadStatus.PAUSED -> Icons.Filled.Pause
            DownloadStatus.COMPLETED -> Icons.Filled.CheckCircle
            DownloadStatus.FAILED -> Icons.Filled.Error
            else -> Icons.Filled.Download
        }
    }
    val tint = when (status) {
        DownloadStatus.DOWNLOADING -> MaterialTheme.colorScheme.primary
        DownloadStatus.COMPLETED -> MaterialTheme.colorScheme.primary
        DownloadStatus.FAILED -> MaterialTheme.colorScheme.error
        DownloadStatus.PAUSED -> MaterialTheme.colorScheme.outline
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Icon(
        imageVector = icon(),
        contentDescription = null,
        modifier = Modifier.size(20.dp),
        tint = tint,
    )
}

@Composable
private fun Badge(text: String, color: Color) {
    Surface(shape = RoundedCornerShape(3.dp), color = color.copy(alpha = 0.15f)) {
        Text(text, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
            style = MaterialTheme.typography.labelSmall, color = color)
    }
}

private fun formatElapsed(seconds: Long): String = when {
    seconds < 60 -> "${seconds}s"
    seconds < 3600 -> "${seconds / 60}m${seconds % 60}s"
    else -> "${seconds / 3600}h${(seconds % 3600) / 60}m"
}

private fun statusLabel(status: DownloadStatus): String = when (status) {
    DownloadStatus.PENDING -> "等待中"
    DownloadStatus.QUEUED -> "排队中"
    DownloadStatus.DOWNLOADING -> "下载中"
    DownloadStatus.PAUSED -> "已暂停"
    DownloadStatus.COMPLETED -> "已完成"
    DownloadStatus.FAILED -> "下载失败"
    DownloadStatus.CANCELLED -> "已取消"
}
