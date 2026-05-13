package com.douyin.extractor.ui.screen

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.douyin.extractor.DouyinException
import com.douyin.extractor.data.downloader.DownloadManager
import com.douyin.extractor.data.local.PreferencesDataStore
import com.douyin.extractor.data.repository.AudioRepository
import com.douyin.extractor.data.repository.BiliRepository
import com.douyin.extractor.data.repository.DouyinRepository
import com.douyin.extractor.data.repository.HistoryRepository
import com.douyin.extractor.data.repository.TranscriberRepository
import com.douyin.extractor.domain.model.DownloadState
import com.douyin.extractor.domain.model.DownloadStatus
import com.douyin.extractor.domain.model.VideoInfo
import kotlinx.coroutines.flow.collect
import com.douyin.extractor.domain.model.WorkflowStep
import com.douyin.extractor.domain.platform.PlatformRouter
import com.douyin.extractor.util.buildTranscriptMarkdown
import com.douyin.extractor.util.getTranscriptStorageDir
import com.douyin.extractor.util.sanitizeFilename
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger
import java.io.File
import javax.inject.Inject

data class HomeUiState(
    val shareUrl: String = "",
    val isLoading: Boolean = false,
    val videoInfo: VideoInfo? = null,
    val downloadState: DownloadState = DownloadState.Idle,
    val currentStep: WorkflowStep = WorkflowStep.IDLE,
    val transcript: String? = null,
    val error: String? = null,
    val segmentIndex: Int = 0,
    val totalSegments: Int = 0,
    val toastMessage: String? = null,
    val galleryProgress: Pair<Int, Int>? = null,
    val galleryDir: String? = null,
    val selectedImageIndices: Set<Int> = emptySet(),
    val animatedStatus: String? = null,
    val imageMode: String = "picture",
    val isBatchMode: Boolean = false,                    // 批量模式开关
    val batchLinks: List<String> = emptyList(),          // 解析出的链接列表
    val batchResults: List<BatchItem> = emptyList(),     // 批量解析结果
    val batchParsing: Boolean = false,                   // 是否正在批量解析
    val batchAnimatedMode: Boolean = false,              // 批量下载图集时是否使用动图模式
    val batchAnimatedFetching: Boolean = false,          // 是否正在后台嗅探动图
    val batchGalleryExpanded: Boolean = false,           // 图集区块是否展开（默认收起）
    val batchVideoExpanded: Boolean = false,             // 视频区块是否展开（默认收起）
    val batchParsingProgress: Pair<Int, Int>? = null,    // 批量解析进度 (current, total)
    val batchParsingStartMs: Long = 0L,                  // 批量解析开始时间戳
    val batchDownloadDone: Int = 0,                      // 批量下载已完成数
    val batchDownloadFailed: Int = 0,                    // 批量下载失败数
    val batchDownloadTotal: Int = 0,                     // 批量下载总数
) {
    val isAnimatedMode: Boolean get() = imageMode == "animated"
    val useMp4: Boolean get() = imageMode != "picture"
    /** 批量结果中视频项的索引列表 */
    val batchVideos: List<Int> get() = batchResults.indices.filter { batchResults[it].info?.contentType != "gallery" }
    /** 批量结果中图集项的索引列表 */
    val batchGalleries: List<Int> get() = batchResults.indices.filter { batchResults[it].info?.contentType == "gallery" }
    /** 批量图集中有动图的项数 */
    val batchAnimatedCount: Int get() = batchResults.count { it.info?.animatedImageVideoUrls?.isNotEmpty() == true }
}

data class BatchItem(
    val link: String,
    val info: VideoInfo?,
    val error: String?,
    val selected: Boolean = true,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val douyinRepo: DouyinRepository,
    private val biliRepo: BiliRepository,
    private val audioRepo: AudioRepository,
    private val transcriberRepo: TranscriberRepository,
    private val historyRepo: HistoryRepository,
    private val downloadManager: DownloadManager,
    private val platformRouter: PlatformRouter,
    private val webViewHelper: com.douyin.extractor.data.remote.DouyinWebViewHelper,
    private val prefs: PreferencesDataStore,
    application: Application,
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var currentVideoFile: File? = null

    fun loadShareUrlAndParse(url: String) { setShareUrl(url); parseVideoInfo() }
    fun setShareUrl(url: String) { _uiState.update { it.copy(shareUrl = url) } }
    fun clearError() { _uiState.update { it.copy(error = null) } }
    fun clearToast() { _uiState.update { it.copy(toastMessage = null) } }

    /** 切换批量模式 */
    fun toggleBatchMode() {
        _uiState.update { it.copy(isBatchMode = !it.isBatchMode, batchLinks = emptyList(), batchResults = emptyList()) }
    }

    /** 切换批量下载动图/静态模式 */
    fun toggleBatchAnimatedMode() {
        _uiState.update { it.copy(batchAnimatedMode = !it.batchAnimatedMode) }
    }

    /** 切换图集区块展开/收起 */
    fun toggleBatchGalleryExpanded() {
        _uiState.update { it.copy(batchGalleryExpanded = !it.batchGalleryExpanded) }
    }

    /** 切换视频区块展开/收起 */
    fun toggleBatchVideoExpanded() {
        _uiState.update { it.copy(batchVideoExpanded = !it.batchVideoExpanded) }
    }

    /** 批量解析：自动从输入文本中提取所有链接并逐个解析 */
    fun parseBatchLinks() {
        val text = _uiState.value.shareUrl
        // <br/> → 换行，去 HTML 标签
        val cleaned = text
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("<[^>]+>"), "")

        // 自动提取所有 http/https URL
        val urlRegex = Regex("""https?://\S+""")
        val allUrls = urlRegex.findAll(cleaned).map { it.value.trimEnd(':', ',', '.', '?', '!', '］', '】') }.toList().distinct()

        if (allUrls.isEmpty()) {
            _uiState.update { it.copy(error = "未找到有效链接") }
            return
        }

        val total = allUrls.size
        val startMs = System.currentTimeMillis()
        _uiState.update { it.copy(batchParsing = true, batchLinks = allUrls, batchResults = emptyList(),
            batchParsingProgress = 0 to total, batchParsingStartMs = startMs, error = null) }

        viewModelScope.launch(Dispatchers.IO) {
            val results = allUrls.mapIndexed { index, url ->
                val item = try {
                    val platform = platformRouter.resolve(url)
                    val info = platform.parse(url)
                    // 记录到历史
                    try { historyRepo.insertParsed(id = info.videoId, title = info.title,
                        downloadUrl = info.url, shareUrl = url, contentType = info.contentType) } catch (_: Exception) {}
                    BatchItem(link = url, info = info, error = null)
                } catch (e: Exception) {
                    BatchItem(link = url, info = null, error = e.message)
                }
                _uiState.update { it.copy(batchParsingProgress = (index + 1) to total) }
                if (index < allUrls.lastIndex) {
                    kotlinx.coroutines.delay(300L + (0..200L).random())  // 300-500ms 间隔，避免触发 WAF
                }
                item
            }
            _uiState.update { it.copy(batchParsing = false, batchResults = results,
                batchParsingProgress = null, batchGalleryExpanded = false, batchVideoExpanded = false,
                toastMessage = "解析完成: ${results.count { it.info != null }}/${results.size}") }

            // 后台嗅探 douyin 图集动图（WebView 后备检测）
            val needSniff = results.mapIndexedNotNull { idx, item ->
                val info = item.info
                if (info != null && info.platform == "douyin" && info.contentType == "gallery" && info.animatedImageVideoUrls.isEmpty())
                    idx to info.videoId
                else null
            }
            if (needSniff.isNotEmpty()) {
                _uiState.update { it.copy(batchAnimatedFetching = true) }
                val done = java.util.concurrent.atomic.AtomicInteger(0)
                val total = needSniff.size
                needSniff.forEach { (idx, videoId) ->
                    launch {
                        try {
                            val urls = webViewHelper.fetchAnimatedMp4Urls(videoId)
                            if (urls.isNotEmpty()) {
                                _uiState.update { state ->
                                    val updated = state.batchResults.toMutableList()
                                    val oldItem = updated[idx]
                                    updated[idx] = oldItem.copy(info = oldItem.info?.copy(animatedImageVideoUrls = urls))
                                    state.copy(batchResults = updated)
                                }
                            }
                        } catch (_: Exception) { /* WebView sniff failed, keep original */ }
                        if (done.incrementAndGet() >= total) {
                            _uiState.update { it.copy(batchAnimatedFetching = false) }
                        }
                    }
                }
            }
        }
    }

    /** 切换批量结果中的选中状态 */
    fun toggleBatchSelection(index: Int) {
        _uiState.update { state ->
            val updated = state.batchResults.toMutableList()
            if (index in updated.indices) {
                updated[index] = updated[index].copy(selected = !updated[index].selected)
            }
            state.copy(batchResults = updated)
        }
    }

    /** 全选/取消全选 */
    fun toggleBatchSelectAll() {
        _uiState.update { state ->
            val allSelected = state.batchResults.all { it.selected }
            state.copy(batchResults = state.batchResults.map { it.copy(selected = !allSelected) })
        }
    }

    /** 批量下载选中的链接 */
    fun downloadBatchSelected() {
        val selected = _uiState.value.batchResults.filter { it.selected && it.info != null }
        if (selected.isEmpty()) return

        val total = selected.size
        val done = AtomicInteger(0)
        val failed = AtomicInteger(0)
        _uiState.update { it.copy(toastMessage = "开始下载 $total 个任务", batchDownloadTotal = total, batchDownloadDone = 0, batchDownloadFailed = 0) }

        for (item in selected) {
            val info = item.info!!
            when {
                info.platform == "bilibili" -> {
                    viewModelScope.launch {
                        val taskId = downloadManager.createTask(url = info.url, title = info.title, platform = "bilibili", fileName = "${info.videoId}.mp4")
                        try {
                            val file = biliRepo.downloadAndMerge(info) { _, d, t, s -> downloadManager.updateProgress(taskId, d, t, s) }
                            downloadManager.finishTask(taskId, file.absolutePath)
                            historyRepo.updateDownloaded(info.videoId, file.absolutePath)
                            done.incrementAndGet()
                        } catch (e: Exception) {
                            downloadManager.failTask(taskId, e.message ?: "下载失败")
                            failed.incrementAndGet()
                        }
                        reportProgress(done, failed, total)
                    }
                }
                info.contentType == "gallery" -> {
                    val useMp4 = _uiState.value.batchAnimatedMode && info.animatedImageVideoUrls.isNotEmpty()
                    val modeLabel = if (useMp4) "动图" else "图集"
                    viewModelScope.launch {
                        val taskId = downloadManager.createTask(url = info.url, title = "${info.title} ($modeLabel)", platform = info.platform, fileName = sanitizeFilename(info.title))
                        try {
                            val p = platformRouter.resolve(info.url)
                            val h = (p as? com.douyin.extractor.data.remote.XhsApiService)?.downloadHeaders ?: p.headers
                            val path = douyinRepo.downloadImages(info, { c, t ->
                                if (downloadManager.isCancelled(taskId)) throw kotlinx.coroutines.CancellationException("已取消")
                                downloadManager.updateProgress(taskId, c.toLong(), t.toLong(), 0)
                            }, h, useMp4)
                            if (downloadManager.isCancelled(taskId)) return@launch
                            downloadManager.finishTask(taskId, path)
                            historyRepo.updateDownloaded(info.videoId, path)
                            done.incrementAndGet()
                        } catch (e: kotlinx.coroutines.CancellationException) { /* 已取消 */ }
                        catch (e: Exception) {
                            downloadManager.failTask(taskId, e.message ?: "下载失败")
                            failed.incrementAndGet()
                        }
                        reportProgress(done, failed, total)
                    }
                }
                else -> {
                    viewModelScope.launch(Dispatchers.IO) {
                        try {
                            val downloadInfo = if (info.platform == "douyin") {
                                platformRouter.resolve(item.link).parse(item.link)
                            } else info
                            if (downloadInfo.url.isBlank()) {
                                val ftId = downloadManager.createTask(url = item.link, title = info.title, platform = info.platform, fileName = "")
                                downloadManager.failTask(ftId, "获取下载链接失败")
                                failed.incrementAndGet()
                                reportProgress(done, failed, total)
                                return@launch
                            }
                            val p = platformRouter.resolve(item.link)
                            val h = (p as? com.douyin.extractor.data.remote.XhsApiService)?.downloadHeaders
                                ?: p.headers.newBuilder()
                                    .add("Referer", "https://www.douyin.com/")
                                    .build()

                            // 快速探测 URL 是否可达
                            try {
                                val probeReq = okhttp3.Request.Builder().url(downloadInfo.url).headers(h).head().build()
                                val probeResp = okhttp3.OkHttpClient.Builder()
                                    .connectTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
                                    .readTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
                                    .build()
                                    .newCall(probeReq).execute()
                                if (!probeResp.isSuccessful) {
                                    probeResp.close()
                                    val ftId = downloadManager.createTask(url = item.link, title = downloadInfo.title, platform = info.platform, fileName = "")
                                    downloadManager.failTask(ftId, "链接已失效 (HTTP ${probeResp.code})")
                                    failed.incrementAndGet()
                                    reportProgress(done, failed, total)
                                    return@launch
                                }
                                probeResp.close()
                            } catch (_: Exception) { /* 探测失败不阻塞，继续尝试下载 */ }

                            val taskId = downloadManager.enqueue(url = downloadInfo.url, title = downloadInfo.title, platform = info.platform, headers = h)
                            historyRepo.updateDownloaded(downloadInfo.videoId, "")

                            try {
                                kotlinx.coroutines.withTimeout(180_000L) {
                                    downloadManager.tasks.first { tasks ->
                                        val task = tasks.find { it.id == taskId }
                                        task?.status == DownloadStatus.COMPLETED || task?.status == DownloadStatus.FAILED
                                    }
                                }
                                val finalStatus = downloadManager.tasks.value.find { it.id == taskId }?.status
                                when (finalStatus) {
                                    DownloadStatus.COMPLETED -> done.incrementAndGet()
                                    else -> failed.incrementAndGet()
                                }
                            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                                downloadManager.cancel(taskId)
                                failed.incrementAndGet()
                            }
                        } catch (e: Exception) {
                            failed.incrementAndGet()
                        }
                        reportProgress(done, failed, total)
                    }
                }
            }
        }
    }

    private fun reportProgress(done: AtomicInteger, failed: AtomicInteger, total: Int) {
        val d = done.get()
        val f = failed.get()
        _uiState.update { it.copy(batchDownloadDone = d, batchDownloadFailed = f) }
        if (d + f >= total) {
            _uiState.update { it.copy(toastMessage = "批量下载完成: $d 成功, $f 失败") }
        }
    }

    /** 清除批量解析结果 */
    fun clearBatchResults() {
        _uiState.update { it.copy(batchLinks = emptyList(), batchResults = emptyList(),
            batchGalleryExpanded = false, batchVideoExpanded = false) }
    }

    fun parseVideoInfo() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null, currentStep = WorkflowStep.PARSING) }
            try {
                val input = _uiState.value.shareUrl
                val platform = platformRouter.resolve(input)
                var info = withContext(Dispatchers.IO) { platform.parse(input) }
                val hasAnim = info.animatedImageVideoUrls.isNotEmpty()
                _uiState.update {
                    it.copy(
                        isLoading = false, videoInfo = info, currentStep = WorkflowStep.IDLE,
                        imageMode = if (hasAnim) "animated" else it.imageMode,
                        animatedStatus = if (hasAnim) "found:${info.animatedImageVideoUrls.size}" else it.animatedStatus,
                    )
                }
                historyRepo.insertParsed(id = info.videoId, title = info.title, downloadUrl = info.url, shareUrl = input, contentType = info.contentType)

                if (info.platform == "douyin" && info.contentType == "gallery" && info.animatedImageVideoUrls.isEmpty()) {
                    _uiState.update { it.copy(animatedStatus = "fetching") }
                    launch {
                        val urls = webViewHelper.fetchAnimatedMp4Urls(info.videoId)
                        if (urls.isNotEmpty()) {
                            _uiState.update {
                                it.copy(
                                    videoInfo = it.videoInfo?.copy(animatedImageVideoUrls = urls),
                                    animatedStatus = "found:${urls.size}",
                                    imageMode = "animated",
                                )
                            }
                        } else _uiState.update { it.copy(animatedStatus = "none") }
                    }
                }
            } catch (e: Exception) {
                val msg = when (e) { is DouyinException -> e.message ?: "解析失败"; else -> "${e.javaClass.simpleName}: ${e.message ?: "未知"}" }
                _uiState.update { it.copy(isLoading = false, error = msg, currentStep = WorkflowStep.IDLE) }
            }
        }
    }

    fun downloadVideo() {
        val vi = _uiState.value.videoInfo ?: return
        if (vi.platform == "bilibili") {
            val taskId = downloadManager.createTask(url = vi.url, title = vi.title, platform = vi.platform, fileName = "${vi.videoId}.mp4")
            viewModelScope.launch {
                try {
                    val file = biliRepo.downloadAndMerge(vi) { _, d, t, s -> downloadManager.updateProgress(taskId, d, t, s) }
                    downloadManager.finishTask(taskId, file.absolutePath)
                    historyRepo.updateDownloaded(vi.videoId, file.absolutePath)
                    try {
                        val values = android.content.ContentValues().apply {
                            put(android.provider.MediaStore.Video.Media.DISPLAY_NAME, file.name)
                            put(android.provider.MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                            put(android.provider.MediaStore.Video.Media.RELATIVE_PATH, "Movies/DouyinGo")
                        }
                        val app = getApplication<Application>()
                        app.contentResolver.insert(android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)?.let { uri ->
                            app.contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
                            downloadManager.storeMediaStoreUri(taskId, uri)
                        }
                    } catch (_: Exception) {}
                    _uiState.update { it.copy(toastMessage = "下载完成") }
                } catch (e: Exception) { downloadManager.failTask(taskId, e.message ?: "下载失败"); _uiState.update { it.copy(error = e.message) } }
            }
            _uiState.update { it.copy(toastMessage = "已添加到下载队列") }
        } else if (vi.platform == "xhs") {
            if (vi.url.isBlank()) { _uiState.update { it.copy(error = "下载链接为空") }; return }
            val p = platformRouter.resolve(_uiState.value.shareUrl)
            val x = p as? com.douyin.extractor.data.remote.XhsApiService
            downloadManager.enqueue(url = vi.url, title = vi.title, platform = vi.platform, headers = x?.downloadHeaders ?: p.headers)
            viewModelScope.launch { historyRepo.updateDownloaded(vi.videoId, "") }
            _uiState.update { it.copy(toastMessage = "已添加到下载队列") }
        } else {
            if (vi.url.isBlank()) { _uiState.update { it.copy(error = "下载链接为空") }; return }
            val p = platformRouter.resolve(_uiState.value.shareUrl)
            downloadManager.enqueue(url = vi.url, title = vi.title, platform = vi.platform, headers = p.headers)
            viewModelScope.launch { historyRepo.updateDownloaded(vi.videoId, "") }
            _uiState.update { it.copy(downloadState = DownloadState.Idle, toastMessage = "已添加到下载队列") }
        }
    }

    fun downloadGallery() {
        val vi = _uiState.value.videoInfo ?: return
        val taskId = downloadManager.createTask(url = vi.url, title = "${vi.title} (图集)", platform = vi.platform, fileName = sanitizeFilename(vi.title), customId = "${vi.videoId}_gallery")
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null, currentStep = WorkflowStep.DOWNLOADING_IMAGES, galleryProgress = null, galleryDir = null) }
            try {
                val p = platformRouter.resolve(_uiState.value.shareUrl)
                val h = (p as? com.douyin.extractor.data.remote.XhsApiService)?.downloadHeaders ?: p.headers
                val path = douyinRepo.downloadImages(vi, { c, t ->
                    _uiState.update { it.copy(galleryProgress = c to t) }; downloadManager.updateProgress(taskId, c.toLong(), t.toLong(), 0)
                }, h, _uiState.value.useMp4)
                downloadManager.finishTask(taskId, path)
                historyRepo.updateDownloaded(vi.videoId, path)
                _uiState.update { it.copy(isLoading = false, currentStep = WorkflowStep.COMPLETE, galleryDir = path, downloadState = DownloadState.Complete(path), toastMessage = "图集下载完成（${vi.imageUrls.size}张）") }
            } catch (e: Exception) {
                downloadManager.failTask(taskId, e.message ?: "下载失败")
                _uiState.update { it.copy(isLoading = false, error = e.message, currentStep = WorkflowStep.ERROR) }
            }
        }
        _uiState.update { it.copy(toastMessage = "已添加到下载队列") }
    }

    fun toggleImageSelection(index: Int) {
        _uiState.update { val c = it.selectedImageIndices; it.copy(selectedImageIndices = if (index in c) c - index else c + index) }
    }

    fun setImageMode(mode: String) {
        _uiState.update { it.copy(imageMode = mode, selectedImageIndices = emptySet()) }
    }

    private fun getUrlForMode(index: Int): String? {
        val info = _uiState.value.videoInfo ?: return null
        return if (_uiState.value.useMp4) info.animatedImageVideoUrls[index] ?: info.imageUrls.getOrNull(index)
        else info.imageUrls.getOrNull(index)
    }

    fun clearSelection() { _uiState.update { it.copy(selectedImageIndices = emptySet()) } }

    fun copyImageLink(index: Int) {
        getUrlForMode(index)?.let { _uiState.update { it.copy(toastMessage = "已复制链接") } }
    }

    fun copySelectedLinks() {
        val s = _uiState.value.selectedImageIndices; if (s.isEmpty()) return
        val urls = s.mapNotNull { getUrlForMode(it) }; if (urls.isEmpty()) return
        val label = when (_uiState.value.imageMode) { "animated" -> "动图"; else -> "图片" }
        _uiState.update { it.copy(toastMessage = "已复制 ${urls.size} 个${label}链接") }
    }

    fun downloadSelectedImages() {
        val info = _uiState.value.videoInfo ?: return
        val sel = _uiState.value.selectedImageIndices; if (sel.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null, currentStep = WorkflowStep.DOWNLOADING_IMAGES, galleryProgress = null) }
            try {
                var done = 0; val total = sel.size; val useMp4 = _uiState.value.useMp4
                for (idx in sel) {
                    val imgUrl = info.imageUrls.getOrNull(idx) ?: continue
                    val mp4Url = info.animatedImageVideoUrls[idx]; val hasAnim = mp4Url != null
                    val dlUrl = if (useMp4 && hasAnim) mp4Url else imgUrl
                    val p = platformRouter.resolve(_uiState.value.shareUrl)
                    val h = (p as? com.douyin.extractor.data.remote.XhsApiService)?.downloadHeaders ?: p.headers
                    douyinRepo.downloadSingleImage(dlUrl, info.title, idx + 1, if (useMp4 && hasAnim) mp4Url else null, h, useMp4)
                    done++; _uiState.update { it.copy(galleryProgress = done to total) }
                }
                _uiState.update { it.copy(isLoading = false, currentStep = WorkflowStep.COMPLETE, galleryDir = "Pictures/DouyinGo/${sanitizeFilename(info.title)}", toastMessage = "已下载 $done 张${if (useMp4) "动图" else "图片"}", selectedImageIndices = emptySet()) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = e.message, currentStep = WorkflowStep.ERROR) }
            }
        }
    }

    fun copyTitle() { _uiState.update { it.copy(toastMessage = "详情已复制") } }

    fun saveTitleAsText() {
        val info = _uiState.value.videoInfo ?: return; val sel = _uiState.value.selectedImageIndices
        viewModelScope.launch {
            try {
                val isAnim = _uiState.value.useMp4
                val label = when (_uiState.value.imageMode) { "animated" -> "动图"; else -> "图片" }
                val text = buildString {
                    appendLine(info.title); appendLine(); appendLine("平台: ${info.platform}")
                    appendLine("类型: ${if (info.contentType == "gallery") "图集" else "视频"}"); appendLine("ID: ${info.videoId}")
                    if (info.description != null) { appendLine(); appendLine("正文:"); appendLine(info.description) }
                    if (info.contentType == "gallery") {
                        appendLine("${label}数: ${info.imageUrls.size} 张")
                        val urls = if (sel.isEmpty()) info.imageUrls.mapIndexed { i, u -> if (isAnim) info.animatedImageVideoUrls[i] ?: u else u }
                        else sel.mapNotNull { if (isAnim) info.animatedImageVideoUrls[it] ?: info.imageUrls.getOrNull(it) else info.imageUrls.getOrNull(it) }
                        urls.forEachIndexed { i, u -> appendLine("链接 ${i + 1}: $u") }
                    } else {
                        if (info.videoQuality != null && info.videoQuality != "default") appendLine("画质: ${info.videoQuality}")
                        appendLine("下载链接: ${info.url}")
                    }
                    if (info.coverUrl != null) appendLine("封面: ${info.coverUrl}")
                }
                val safeName = sanitizeFilename(info.title)
                withContext(Dispatchers.IO) {
                    val values = android.content.ContentValues().apply {
                        put(android.provider.MediaStore.Files.FileColumns.DISPLAY_NAME, "${safeName}.txt")
                        put(android.provider.MediaStore.Files.FileColumns.MIME_TYPE, "text/plain")
                        put(android.provider.MediaStore.Files.FileColumns.RELATIVE_PATH, "Documents/DouyinGo")
                    }
                    val uri = getApplication<android.app.Application>().contentResolver.insert(android.provider.MediaStore.Files.getContentUri("external"), values) ?: throw Exception("无法创建文件")
                    getApplication<android.app.Application>().contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                }
                _uiState.update { it.copy(toastMessage = "已保存到 Documents/DouyinGo") }
            } catch (e: Exception) { _uiState.update { it.copy(error = "保存失败: ${e.message}") } }
        }
    }

    fun resetState() { _uiState.update { HomeUiState() } }
    fun extractTranscript() { _uiState.update { it.copy(error = "提取文案: 功能开发中") } }
    fun saveTranscriptToPublicDir() { _uiState.update { it.copy(error = "保存文案: 功能开发中") } }
}
