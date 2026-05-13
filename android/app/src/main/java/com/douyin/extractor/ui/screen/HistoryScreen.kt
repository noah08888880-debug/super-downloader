package com.douyin.extractor.ui.screen

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.douyin.extractor.data.local.HistoryItem
import com.douyin.extractor.ui.NavigationCoordinator
import com.douyin.extractor.ui.components.HistoryItemCard

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel = hiltViewModel(),
    coordinator: NavigationCoordinator? = null,
    onNavigateHome: (() -> Unit)? = null,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showDeleteAllDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var showCheckboxes by remember { mutableStateOf(false) }

    fun doExport(format: String) {
        try {
            val toExport = if (selectedIds.isNotEmpty()) {
                uiState.items.filter { it.id in selectedIds }
            } else {
                uiState.items
            }
            val text = if (format == "json") {
                val arr = org.json.JSONArray()
                toExport.forEach { item ->
                    arr.put(org.json.JSONObject().apply {
                        put("id", item.id); put("title", item.title)
                        put("downloadUrl", item.downloadUrl); put("shareUrl", item.shareUrl)
                        put("contentType", item.contentType); put("status", item.status)
                        put("createdAt", item.createdTimestamp)
                        item.videoFilePath?.let { put("videoFilePath", it) }
                        item.transcriptText?.let { put("transcriptText", it) }
                        item.transcriptFilePath?.let { put("transcriptFilePath", it) }
                    })
                }
                arr.toString(2)
            } else if (format == "copy") {
                toExport.joinToString("\n") { "${it.title}\n${it.shareUrl}" }
            } else {
                toExport.joinToString("\n\n") { item ->
                    listOfNotNull(
                        "标题: ${item.title}",
                        "类型: ${item.contentType}",
                        "状态: ${item.status}",
                        "分享链接: ${item.shareUrl}",
                        "下载链接: ${item.downloadUrl}",
                        item.videoFilePath?.let { "文件路径: $it" },
                        item.transcriptText?.let { "文案: $it" },
                        "时间: ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.CHINA).format(java.util.Date(item.createdTimestamp))}",
                    ).joinToString("\n")
                }
            }

            if (format == "copy") {
                // Copy links to clipboard
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("history", text))
                Toast.makeText(context, "已复制 ${toExport.size} 条链接", Toast.LENGTH_SHORT).show()
            } else {
                // Export as file and share
                val ext = if (format == "json") "json" else "txt"
                val mime = if (format == "json") "application/json" else "text/plain"
                val file = java.io.File(context.cacheDir, "history_export.$ext")
                file.writeText(text)
                val uri = androidx.core.content.FileProvider.getUriForFile(
                    context, "${context.packageName}.fileprovider", file
                )
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = mime
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(shareIntent, "导出历史记录"))
            }
            selectedIds = emptySet(); showCheckboxes = false
        } catch (e: Exception) {
            Toast.makeText(context, "导出失败: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun toggleSelection(id: String) {
        selectedIds = if (id in selectedIds) {
            val next = selectedIds - id
            if (next.isEmpty()) showCheckboxes = false
            next
        } else {
            selectedIds + id
        }
    }

    if (showDeleteAllDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAllDialog = false },
            title = { Text("清空历史记录") },
            text = { Text("确定要删除所有历史记录吗？此操作不可撤销。") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteAll()
                    showDeleteAllDialog = false
                }) {
                    Text("确定删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllDialog = false }) {
                    Text("取消")
                }
            },
        )
    }

    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("导出 / 复制") },
            text = {
                val count = if (selectedIds.isNotEmpty()) selectedIds.size else uiState.items.size
                Text("已选 $count 条记录，请选择操作:")
            },
            confirmButton = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                ) {
                    TextButton(onClick = {
                        doExport("json")
                        showExportDialog = false
                    }) { Text("导出 JSON") }
                    TextButton(onClick = {
                        doExport("txt")
                        showExportDialog = false
                    }) { Text("导出 TXT") }
                    TextButton(onClick = {
                        doExport("copy")
                        showExportDialog = false
                    }) { Text("复制链接") }
                }
            },
            dismissButton = {
                TextButton(onClick = { showExportDialog = false }) {
                    Text("取消")
                }
            },
        )
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "历史记录",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            if (uiState.items.isNotEmpty()) {
                // Export button
                IconButton(onClick = { showExportDialog = true }) {
                    Icon(
                        Icons.Outlined.ContentCopy,
                        contentDescription = "导出",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                // Toggle checkbox mode
                IconButton(onClick = {
                    showCheckboxes = !showCheckboxes
                    if (!showCheckboxes) selectedIds = emptySet()
                }) {
                    Icon(
                        if (showCheckboxes) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                        contentDescription = "多选",
                        tint = if (showCheckboxes) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (showCheckboxes) {
                    IconButton(onClick = {
                        if (selectedIds.size == uiState.items.size) {
                            selectedIds = emptySet(); showCheckboxes = false
                        } else {
                            selectedIds = uiState.items.map { it.id }.toSet()
                        }
                    }) {
                        Text(
                            if (selectedIds.size == uiState.items.size) "取消" else "全选",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (selectedIds.isNotEmpty()) {
                        IconButton(onClick = {
                            viewModel.deleteSelected(selectedIds)
                            Toast.makeText(context, "已删除 ${selectedIds.size} 条记录", Toast.LENGTH_SHORT).show()
                            selectedIds = emptySet(); showCheckboxes = false
                        }) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = "删除选中",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
                Spacer(Modifier.width(4.dp))
                IconButton(onClick = { showDeleteAllDialog = true }) {
                    Icon(
                        Icons.Outlined.DeleteForever,
                        contentDescription = "清空历史",
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        if (uiState.isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else if (uiState.items.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "暂无历史记录",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "解析视频后将自动记录在这里",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(uiState.items, key = { it.id }) { item ->
                    val dismissState = rememberSwipeToDismissBoxState(
                        confirmValueChange = { value ->
                            if (value == SwipeToDismissBoxValue.EndToStart) {
                                viewModel.deleteItem(item.id)
                                true
                            } else false
                        }
                    )
                    SwipeToDismissBox(
                        state = dismissState,
                        backgroundContent = {
                            val color by animateColorAsState(
                                if (dismissState.targetValue == SwipeToDismissBoxValue.EndToStart)
                                    MaterialTheme.colorScheme.errorContainer
                                else MaterialTheme.colorScheme.surfaceVariant,
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(color, shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                    .padding(horizontal = 20.dp),
                                contentAlignment = Alignment.CenterEnd,
                            ) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = "删除",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        },
                        enableDismissFromStartToEnd = false,
                        enableDismissFromEndToStart = true,
                    ) {
                        HistoryItemCard(
                            item = item,
                            onClick = { viewModel.selectItem(item) },
                            isSelected = item.id in selectedIds,
                            onToggleSelection = { toggleSelection(item.id) },
                            showCheckbox = showCheckboxes,
                        )
                    }
                }
            }
        }
    }

    // Detail dialog
    uiState.selectedItem?.let { item ->
        HistoryDetailDialog(
            item = item,
            onDismiss = { viewModel.clearSelection() },
            onDelete = {
                viewModel.deleteItem(item.id)
                viewModel.clearSelection()
            },
            onReopen = if (coordinator != null && onNavigateHome != null) {
                {
                    coordinator.openOnHome(item.shareUrl)
                    onNavigateHome()
                    viewModel.clearSelection()
                }
            } else null,
            context = context,
        )
    }
}

@Composable
private fun HistoryDetailDialog(
    item: HistoryItem,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    onReopen: (() -> Unit)?,
    context: Context,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(item.title, maxLines = 2, style = MaterialTheme.typography.titleMedium)
        },
        text = {
            Column {
                DetailRow("视频 ID", item.id, context)
                DetailRow("状态", when (item.status) {
                    HistoryItem.STATUS_PARSED -> "已解析"
                    HistoryItem.STATUS_DOWNLOADED -> "已下载"
                    HistoryItem.STATUS_TRANSCRIBED -> "已提取文案"
                    else -> ""
                }, context, showCopy = false)

                if (item.transcriptText != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "文案预览:",
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Text(
                        item.transcriptText.take(200) + if (item.transcriptText.length > 200) "..." else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = onDelete) {
                    Icon(
                        Icons.Outlined.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.width(8.dp))
                if (onReopen != null) {
                    TextButton(onClick = onReopen) {
                        Text("重新查看", color = MaterialTheme.colorScheme.primary)
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) {
                    Text("关闭")
                }
            }
        },
        dismissButton = null,
    )
}

@Composable
private fun DetailRow(label: String, value: String, context: Context, showCopy: Boolean = true) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "$label: ",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
        )
        if (showCopy) {
            IconButton(
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("label", value))
                    Toast.makeText(context, "已复制", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.height(24.dp),
            ) {
                Icon(
                    Icons.Outlined.ContentCopy,
                    contentDescription = "复制",
                    modifier = Modifier.height(14.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
