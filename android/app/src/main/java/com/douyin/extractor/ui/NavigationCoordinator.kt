package com.douyin.extractor.ui

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NavigationCoordinator @Inject constructor() {
    private val _pendingShareUrl = MutableStateFlow<String?>(null)
    val pendingShareUrl: StateFlow<String?> = _pendingShareUrl.asStateFlow()

    fun openOnHome(shareUrl: String) {
        _pendingShareUrl.value = shareUrl
    }

    fun consumePending(): String? {
        val v = _pendingShareUrl.value
        _pendingShareUrl.value = null
        return v
    }
}
