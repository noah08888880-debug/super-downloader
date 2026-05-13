package com.douyin.extractor.ui.screen

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.douyin.extractor.data.downloader.DownloadManager
import com.douyin.extractor.data.extractor.AudioExtractionManager
import com.douyin.extractor.domain.model.DownloadStatus
import com.douyin.extractor.domain.model.DownloadTask
import com.douyin.extractor.domain.model.ExtractionStatus
import com.douyin.extractor.domain.model.ExtractionTask
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AudioExtractionUiState(
    val availableVideos: List<DownloadTask> = emptyList(),
    val extractionTasks: List<ExtractionTask> = emptyList(),
    val selectedVideoIds: Set<String> = emptySet(),
    val selectedTab: Int = 0,
    val toastMessage: String? = null,
) {
    val activeExtractions: List<ExtractionTask>
        get() = extractionTasks.filter { it.isActive }
    val completedExtractions: List<ExtractionTask>
        get() = extractionTasks.filter { it.isTerminal }
    val extractedIds: Set<String>
        get() = extractionTasks.filter {
            it.status == ExtractionStatus.COMPLETED || it.status == ExtractionStatus.EXTRACTING || it.status == ExtractionStatus.QUEUED
        }.map { it.id }.toSet()
}

@HiltViewModel
class AudioExtractionViewModel @Inject constructor(
    private val extractionManager: AudioExtractionManager,
    private val downloadManager: DownloadManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AudioExtractionUiState())
    val uiState: StateFlow<AudioExtractionUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            downloadManager.tasks.collect { taskList ->
                val videos = taskList.filter {
                    it.status == DownloadStatus.COMPLETED &&
                        it.platform.isNotBlank() &&
                        !it.id.contains("gallery") &&
                        !it.title.contains("图集") &&
                        it.filePath.endsWith(".mp4")
                }
                _uiState.update { it.copy(availableVideos = videos) }
            }
        }
        viewModelScope.launch {
            extractionManager.tasks.collect { taskList ->
                _uiState.update { it.copy(extractionTasks = taskList) }
            }
        }
    }

    fun selectTab(index: Int) {
        _uiState.update { it.copy(selectedTab = index) }
    }

    fun toggleSelection(videoId: String) {
        _uiState.update { state ->
            val next = if (videoId in state.selectedVideoIds) {
                state.selectedVideoIds - videoId
            } else {
                state.selectedVideoIds + videoId
            }
            state.copy(selectedVideoIds = next)
        }
    }

    fun toggleSelectAll() {
        _uiState.update { state ->
            val unextractedIds = state.availableVideos
                .filter { it.id !in state.extractedIds }
                .map { it.id }.toSet()
            if (state.selectedVideoIds.size == unextractedIds.size && unextractedIds.isNotEmpty()) {
                state.copy(selectedVideoIds = emptySet())
            } else {
                state.copy(selectedVideoIds = unextractedIds)
            }
        }
    }

    fun extractSelected() {
        val state = _uiState.value
        val selected = state.availableVideos
            .filter { it.id in state.selectedVideoIds && it.id !in state.extractedIds }

        // 单选：如果没勾选但只有一条未提取的视频，直接提取这一条
        val targets = if (selected.isEmpty() && state.availableVideos.size == 1) {
            val v = state.availableVideos.first()
            if (v.id !in state.extractedIds) listOf(v) else emptyList()
        } else selected

        if (targets.isEmpty()) return

        val items = targets.map { Triple(it.id, it.title, it.filePath) }
        extractionManager.enqueueBatch(items)
        _uiState.update {
            it.copy(
                selectedVideoIds = emptySet(),
                selectedTab = 1,
                toastMessage = "已添加 ${items.size} 个提取任务",
            )
        }
    }

    fun cancelExtraction(taskId: String) {
        extractionManager.cancel(taskId)
    }

    fun removeTask(taskId: String) {
        extractionManager.remove(taskId)
        _uiState.update { it.copy(toastMessage = "已删除记录") }
    }

    fun deleteWithFile(taskId: String) {
        extractionManager.deleteWithFile(taskId)
        _uiState.update { it.copy(toastMessage = "已删除记录和文件") }
    }

    fun deleteSelected(ids: Set<String>) {
        extractionManager.deleteSelected(ids)
        _uiState.update { it.copy(toastMessage = "已删除 ${ids.size} 条记录") }
    }

    fun deleteSelectedWithFiles(ids: Set<String>) {
        extractionManager.deleteSelectedWithFiles(ids)
        _uiState.update { it.copy(toastMessage = "已删除 ${ids.size} 条记录和文件") }
    }

    fun clearTerminal() {
        extractionManager.clearTerminal()
        _uiState.update { it.copy(toastMessage = "已清除已完成记录") }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }
}
