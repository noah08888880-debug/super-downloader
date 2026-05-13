package com.douyin.extractor.ui.screen

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.douyin.extractor.data.local.HistoryItem
import com.douyin.extractor.data.repository.HistoryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HistoryUiState(
    val items: List<HistoryItem> = emptyList(),
    val isLoading: Boolean = true,
    val selectedItem: HistoryItem? = null,
)

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val historyRepo: HistoryRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HistoryUiState())
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            historyRepo.getAllFlow().collect { items ->
                _uiState.update { it.copy(items = items, isLoading = false) }
            }
        }
    }

    fun selectItem(item: HistoryItem) {
        _uiState.update { it.copy(selectedItem = item) }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedItem = null) }
    }

    fun deleteItem(id: String) {
        viewModelScope.launch {
            historyRepo.deleteById(id)
        }
    }

    fun deleteAll() {
        viewModelScope.launch {
            historyRepo.deleteAll()
        }
    }

    fun deleteSelected(ids: Set<String>) {
        viewModelScope.launch {
            ids.forEach { historyRepo.deleteById(it) }
        }
    }
}
