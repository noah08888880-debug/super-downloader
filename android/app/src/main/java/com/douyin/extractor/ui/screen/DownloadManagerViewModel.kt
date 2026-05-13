package com.douyin.extractor.ui.screen

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.douyin.extractor.data.downloader.DownloadManager
import com.douyin.extractor.domain.model.DownloadStatus
import com.douyin.extractor.domain.model.DownloadTask
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DownloadManagerUiState(
    val tasks: List<DownloadTask> = emptyList(),
    val selectedTab: Int = 0,
    val toastMessage: String? = null,
) {
    val activeTasks: List<DownloadTask>
        get() = tasks.filter { it.isActive || it.status == DownloadStatus.PAUSED }
    val completedTasks: List<DownloadTask>
        get() = tasks.filter { it.isTerminal }
}

@HiltViewModel
class DownloadManagerViewModel @Inject constructor(
    private val downloadManager: DownloadManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DownloadManagerUiState())
    val uiState: StateFlow<DownloadManagerUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            downloadManager.tasks.collect { taskList ->
                _uiState.update { it.copy(tasks = taskList) }
            }
        }
    }

    fun selectTab(index: Int) {
        _uiState.update { it.copy(selectedTab = index) }
    }

    fun pauseTask(taskId: String) {
        downloadManager.pause(taskId)
    }

    fun resumeTask(taskId: String) {
        downloadManager.resume(taskId)
    }

    fun cancelTask(taskId: String) {
        downloadManager.cancel(taskId)
    }

    fun removeTask(taskId: String) {
        downloadManager.remove(taskId)
    }

    fun deleteWithFile(taskId: String) {
        downloadManager.deleteWithFile(taskId)
        _uiState.update { it.copy(toastMessage = "已删除记录和文件") }
    }

    fun clearCompleted() {
        downloadManager.clearTerminal()
    }

    fun deleteSelected(ids: Set<String>) {
        ids.forEach { downloadManager.remove(it) }
        _uiState.update { it.copy(toastMessage = "已删除 ${ids.size} 条记录") }
    }

    fun deleteSelectedWithFiles(ids: Set<String>) {
        ids.forEach { downloadManager.deleteWithFile(it) }
        _uiState.update { it.copy(toastMessage = "已删除 ${ids.size} 条记录和文件") }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }
}
