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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.RotateLeft
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.douyin.extractor.domain.model.DownloadStatus
import com.douyin.extractor.ui.components.DownloadTaskCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadManagerScreen(
    viewModel: DownloadManagerViewModel = hiltViewModel(),
    onNavigateToHistory: (() -> Unit)? = null,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showClearDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var showCheckboxes by remember { mutableStateOf(false) }

    fun toggleSelection(id: String) {
        selectedIds = if (id in selectedIds) {
            val next = selectedIds - id; if (next.isEmpty()) showCheckboxes = false; next
        } else selectedIds + id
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
            text = { Text("确定要清除所有已完成的下载记录吗？（不会删除已下载的文件）") },
            confirmButton = {
                TextButton(onClick = { viewModel.clearCompleted(); showClearDialog = false }) {
                    Text("确定", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { showClearDialog = false }) { Text("取消") } },
        )
    }

    // Delete confirmation dialog
    val deleteTarget = showDeleteDialog
    if (deleteTarget != null) {
        val (targetId, deleteFiles) = deleteTarget
        val isMulti = targetId == "selected"
        AlertDialog(
            onDismissRequest = { showDeleteDialog = null },
            title = { Text(if (deleteFiles) "删除记录和文件" else "删除记录") },
            text = {
                val count = if (isMulti) selectedIds.size else 1
                val msg = if (deleteFiles) "确定要删除${if (isMulti) "选中的 $count 条记录及其文件" else "这条下载记录和文件"}吗？此操作不可恢复。"
                    else "确定要删除${if (isMulti) "选中的 $count 条记录" else "这条下载记录"}吗？"
                Text(msg)
            },
            confirmButton = {
                TextButton(onClick = {
                    if (isMulti) {
                        if (deleteFiles) viewModel.deleteSelectedWithFiles(selectedIds)
                        else viewModel.deleteSelected(selectedIds)
                        selectedIds = emptySet(); showCheckboxes = false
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
                title = { Text("下载管理", fontWeight = FontWeight.Bold) },
                actions = {
                    if (onNavigateToHistory != null) {
                        IconButton(onClick = onNavigateToHistory) {
                            Icon(Icons.Outlined.RotateLeft, "历史记录", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    if (uiState.completedTasks.isNotEmpty()) {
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
                    text = { Text("下载中 (${uiState.activeTasks.size})") })
                Tab(selected = uiState.selectedTab == 1, onClick = { viewModel.selectTab(1) },
                    text = { Text("已完成 (${uiState.completedTasks.size})") })
            }

            val displayTasks = if (uiState.selectedTab == 0) uiState.activeTasks else uiState.completedTasks

            if (displayTasks.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (uiState.selectedTab == 0) "暂无下载任务" else "暂无已完成的下载",
                            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        Text(if (uiState.selectedTab == 0) "在首页粘贴链接开始下载" else "",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                // Multi-select controls (completed tab only)
                if (uiState.selectedTab == 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = {
                            showCheckboxes = !showCheckboxes
                            if (!showCheckboxes) selectedIds = emptySet()
                        }) {
                            Icon(
                                if (showCheckboxes) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                                "多选", tint = if (showCheckboxes) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (showCheckboxes) {
                            TextButton(onClick = {
                                if (selectedIds.size == displayTasks.size) {
                                    selectedIds = emptySet(); showCheckboxes = false
                                } else selectedIds = displayTasks.map { it.id }.toSet()
                            }) {
                                Text(if (selectedIds.size == displayTasks.size) "取消" else "全选",
                                    style = MaterialTheme.typography.labelMedium)
                            }
                            if (selectedIds.isNotEmpty()) {
                                IconButton(onClick = { showDeleteDialog = Pair("selected", false) }) {
                                    Icon(Icons.Filled.Delete, "删除选中记录", tint = MaterialTheme.colorScheme.outline)
                                }
                                IconButton(onClick = { showDeleteDialog = Pair("selected", true) }) {
                                    Icon(Icons.Filled.DeleteForever, "删除选中记录和文件", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(displayTasks, key = { it.id }) { task ->
                        DownloadTaskCard(
                            task = task,
                            showCheckbox = showCheckboxes && uiState.selectedTab == 1,
                            isSelected = task.id in selectedIds,
                            onToggleSelection = { toggleSelection(task.id) },
                            onPause = { viewModel.pauseTask(task.id) },
                            onResume = { viewModel.resumeTask(task.id) },
                            onCancel = { viewModel.cancelTask(task.id) },
                            onRemove = { showDeleteDialog = Pair(task.id, false) },
                            onDeleteWithFile = { showDeleteDialog = Pair(task.id, true) },
                        )
                    }
                }
            }
        }
    }
}
