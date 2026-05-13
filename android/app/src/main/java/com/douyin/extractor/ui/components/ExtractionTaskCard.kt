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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.douyin.extractor.domain.model.ExtractionStatus
import com.douyin.extractor.domain.model.ExtractionTask

@Composable
fun ExtractionTaskCard(
    task: ExtractionTask,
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
                val icon = when (task.status) {
                    ExtractionStatus.COMPLETED -> Icons.Filled.CheckCircle
                    ExtractionStatus.FAILED -> Icons.Filled.Error
                    ExtractionStatus.EXTRACTING -> Icons.Filled.MusicNote
                    ExtractionStatus.CANCELLED -> Icons.Filled.Cancel
                    else -> Icons.Filled.Schedule
                }
                val iconTint = when (task.status) {
                    ExtractionStatus.EXTRACTING -> MaterialTheme.colorScheme.primary
                    ExtractionStatus.COMPLETED -> MaterialTheme.colorScheme.primary
                    ExtractionStatus.FAILED -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = iconTint,
                )
                Spacer(Modifier.width(8.dp))

                Text(
                    text = task.videoTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                // Action buttons
                when {
                    task.isActive -> {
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
                    task.isTerminal -> {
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

            // Progress bar for active tasks
            if (task.isActive) {
                LinearProgressIndicator(
                    progress = { task.progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(4.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = statusLabel(task.status),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            // Status + metadata for terminal tasks
            if (task.isTerminal) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                statusLabel(task.status),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (task.status == ExtractionStatus.COMPLETED)
                                    MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.error,
                            )
                            if (task.audioSizeBytes > 0) {
                                Text(
                                    task.formattedSize,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (task.durationSeconds > 0) {
                                Text(
                                    task.formattedDuration,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    if (task.status == ExtractionStatus.COMPLETED) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            task.audioFilePath.substringAfterLast("/"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (task.errorMessage != null) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            task.errorMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

private fun statusLabel(status: ExtractionStatus): String = when (status) {
    ExtractionStatus.QUEUED -> "排队中"
    ExtractionStatus.EXTRACTING -> "提取中"
    ExtractionStatus.COMPLETED -> "已完成"
    ExtractionStatus.FAILED -> "提取失败"
    ExtractionStatus.CANCELLED -> "已取消"
}
