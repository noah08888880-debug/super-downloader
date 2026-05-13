package com.douyin.extractor.ui.screen

import android.widget.Toast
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.douyin.extractor.domain.model.DownloadTask
import com.douyin.extractor.ui.components.ExtractionTaskCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioExtractionScreen(
    viewModel: AudioExtractionViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showClearDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var extractionSelectedIds by remember { mutableStateOf(setOf<String>()) }

    fun toggleExtractionSelection(id: String) {
        extractionSelectedIds = if (id in extractionSelectedIds) {
            extractionSelectedIds - id
        } else extractionSelectedIds + id
    }

    LaunchedEffect(uiState.toastMessage) {
        uiState.toastMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearToast()
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("清除已完成的记录") },
            text = { Text("确定要清除所有已完成的提取记录吗？（不会删除已提取的音频文件）") },
            confirmButton = {
                TextButton(onClick = { viewModel.clearTerminal(); showClearDialog = false }) {
                    Text("确定", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { showClearDialog = false }) { Text("取消") } },
        )
    }

    val deleteTarget = showDeleteDialog
    if (deleteTarget != null) {
        val (targetId, deleteFiles) = deleteTarget
        val isMulti = targetId == "selected"
        AlertDialog(
            onDismissRequest = { showDeleteDialog = null },
            title = { Text(if (deleteFiles) "删除记录和文件" else "删除记录") },
            text = {
                val count = if (isMulti) extractionSelectedIds.size else 1
                val msg = if (deleteFiles)
                    "确定要删除${if (isMulti) "选中的 $count 条记录及其文件" else "这条提取记录和文件"}吗？此操作不可恢复。"
                else
                    "确定要删除${if (isMulti) "选中的 $count 条记录" else "这条提取记录"}吗？"
                Text(msg)
            },
            confirmButton = {
                TextButton(onClick = {
                    if (isMulti) {
                        if (deleteFiles) viewModel.deleteSelectedWithFiles(extractionSelectedIds)
                        else viewModel.deleteSelected(extractionSelectedIds)
                        extractionSelectedIds = emptySet()
                    } else {
                        if (deleteFiles) viewModel.deleteWithFile(targetId)
                        else viewModel.removeTask(targetId)
                    }
                    showDeleteDialog = null
                }) { Text("确定删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { showDeleteDialog = null }) { Text("取消") } },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("音频提取", fontWeight = FontWeight.Bold) },
                actions = {
                    if (uiState.completedExtractions.isNotEmpty()) {
                        IconButton(onClick = { showClearDialog = true }) {
                            Icon(Icons.Filled.DeleteSweep, "清除已完成")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            TabRow(selectedTabIndex = uiState.selectedTab) {
                Tab(selected = uiState.selectedTab == 0, onClick = { viewModel.selectTab(0) },
                    text = { Text("视频列表 (${uiState.availableVideos.size})") })
                Tab(selected = uiState.selectedTab == 1, onClick = { viewModel.selectTab(1) },
                    text = { Text("提取中 (${uiState.activeExtractions.size})") })
                Tab(selected = uiState.selectedTab == 2, onClick = { viewModel.selectTab(2) },
                    text = { Text("已完成 (${uiState.completedExtractions.size})") })
            }

            when (uiState.selectedTab) {
                0 -> VideoListTab(
                    videos = uiState.availableVideos,
                    extractedIds = uiState.extractedIds,
                    selectedIds = uiState.selectedVideoIds,
                    onToggleSelection = { viewModel.toggleSelection(it) },
                    onSelectAll = { viewModel.toggleSelectAll() },
                    onExtractSelected = { viewModel.extractSelected() },
                )
                1 -> ExtractionTaskList(
                    tasks = uiState.activeExtractions,
                    showCheckboxes = false,
                    selectedIds = extractionSelectedIds,
                    onToggleSelection = { toggleExtractionSelection(it) },
                    onCancel = { viewModel.cancelExtraction(it) },
                    onRemove = {},
                    onDeleteWithFile = {},
                )
                2 -> {
                    val completedTasks = uiState.completedExtractions
                    if (completedTasks.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("暂无提取任务", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            // 全选 + 批量删除 始终可见
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "共 ${completedTasks.size} 条记录",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = {
                                        val allIds = completedTasks.map { it.id }.toSet()
                                        extractionSelectedIds = if (extractionSelectedIds.size == allIds.size) emptySet() else allIds
                                    }) {
                                        Text(
                                            if (extractionSelectedIds.size == completedTasks.size && completedTasks.isNotEmpty()) "取消全选" else "全选",
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                    }
                                    if (extractionSelectedIds.isNotEmpty()) {
                                        IconButton(onClick = { showDeleteDialog = Pair("selected", false) }) {
                                            Icon(Icons.Filled.Delete, "删除选中记录", tint = MaterialTheme.colorScheme.outline)
                                        }
                                        IconButton(onClick = { showDeleteDialog = Pair("selected", true) }) {
                                            Icon(Icons.Filled.DeleteForever, "删除选中记录和文件", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                            LazyColumn(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(completedTasks, key = { it.id }) { task ->
                                    ExtractionTaskCard(
                                        task = task,
                                        showCheckbox = true,
                                        isSelected = task.id in extractionSelectedIds,
                                        onToggleSelection = { toggleExtractionSelection(task.id) },
                                        onCancel = null,
                                        onRemove = { showDeleteDialog = Pair(task.id, false) },
                                        onDeleteWithFile = { showDeleteDialog = Pair(task.id, true) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoListTab(
    videos: List<DownloadTask>,
    extractedIds: Set<String>,
    selectedIds: Set<String>,
    onToggleSelection: (String) -> Unit,
    onSelectAll: () -> Unit,
    onExtractSelected: () -> Unit,
) {
    if (videos.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.Filled.MusicNote,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "暂无已下载的视频",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "在首页下载视频后可在此提取音频",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    } else {
        val unextractedCount = videos.count { it.id !in extractedIds }
        val unextractedIds = videos.filter { it.id !in extractedIds }.map { it.id }.toSet()
        val selectableCount = selectedIds.count { it in unextractedIds }

        Column(modifier = Modifier.fillMaxSize()) {
            // 全选/取消 始终可见
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "共 ${videos.size} 个视频，${unextractedCount} 个可提取",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onSelectAll) {
                    val allSelected = unextractedIds.isNotEmpty() && selectedIds.containsAll(unextractedIds)
                    Text(
                        if (allSelected) "取消全选" else "全选",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(videos, key = { it.id }) { video ->
                    val alreadyExtracted = video.id in extractedIds
                    VideoCard(
                        title = video.title,
                        platform = video.platform,
                        alreadyExtracted = alreadyExtracted,
                        isSelected = video.id in selectedIds,
                        enabled = !alreadyExtracted,
                        onToggle = { onToggleSelection(video.id) },
                    )
                }
                item { Spacer(Modifier.height(80.dp)) }
            }

            // 底部提取按钮，有选中时显示
            if (selectableCount > 0) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    tonalElevation = 3.dp,
                    shadowElevation = 8.dp,
                ) {
                    Button(
                        onClick = onExtractSelected,
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    ) {
                        Icon(Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("提取选中音频 ($selectableCount)")
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoCard(
    title: String,
    platform: String,
    alreadyExtracted: Boolean,
    isSelected: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 复选框始终显示
            IconButton(
                onClick = { if (enabled) onToggle() },
                modifier = Modifier.size(32.dp),
                enabled = enabled,
            ) {
                Icon(
                    if (isSelected && enabled) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                    contentDescription = "选择",
                    modifier = Modifier.size(20.dp),
                    tint = when {
                        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                        isSelected -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            Spacer(Modifier.width(4.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = when (platform) {
                            "douyin" -> Color(0xFF111111)
                            "xhs" -> Color(0xFFFF2442)
                            else -> Color(0xFFFB7299)
                        },
                    ) {
                        Text(
                            platform.uppercase(),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    if (alreadyExtracted) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "已提取",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExtractionTaskList(
    tasks: List<com.douyin.extractor.domain.model.ExtractionTask>,
    showCheckboxes: Boolean,
    selectedIds: Set<String>,
    onToggleSelection: (String) -> Unit,
    onCancel: ((String) -> Unit)?,
    onRemove: (String) -> Unit,
    onDeleteWithFile: (String) -> Unit,
    multiSelectActions: (@Composable () -> Unit)? = null,
) {
    if (tasks.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "暂无提取任务",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            multiSelectActions?.invoke()

            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(tasks, key = { it.id }) { task ->
                    ExtractionTaskCard(
                        task = task,
                        showCheckbox = showCheckboxes,
                        isSelected = task.id in selectedIds,
                        onToggleSelection = { onToggleSelection(task.id) },
                        onCancel = if (onCancel != null) {{ onCancel(task.id) }} else null,
                        onRemove = { onRemove(task.id) },
                        onDeleteWithFile = { onDeleteWithFile(task.id) },
                    )
                }
            }
        }
    }
}
