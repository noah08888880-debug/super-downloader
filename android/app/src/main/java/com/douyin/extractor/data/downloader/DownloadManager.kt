package com.douyin.extractor.data.downloader

import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import android.util.Log
import com.douyin.extractor.data.local.DownloadTaskEntity
import com.douyin.extractor.data.local.dao.DownloadTaskDao
import com.douyin.extractor.domain.model.DownloadStatus
import com.douyin.extractor.domain.model.DownloadTask
import com.douyin.extractor.util.DOUYIN_HEADERS
import com.douyin.extractor.util.getVideoStorageDir
import com.douyin.extractor.util.sanitizeFilename
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.Headers
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Download queue manager. Equivalent to DownKyi's DownloadService.
 * Controls concurrent downloads, pause/resume/cancel, and persistence.
 * Progress is tracked in-memory and flushed to DB on state transitions.
 */
@Singleton
class DownloadManager @Inject constructor(
    private val taskDao: DownloadTaskDao,
    @ApplicationContext private val context: Context,
) {
    companion object {
        private const val TAG = "DownloadManager"
        private const val MAX_CONCURRENT = 2
        private const val DEFAULT_CHUNKS = 4
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val semaphore = Semaphore(MAX_CONCURRENT)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val pauseFlags = ConcurrentHashMap<String, Boolean>()
    private val cancelFlags = ConcurrentHashMap<String, Boolean>()
    private val runningProgress = ConcurrentHashMap<String, DownloadTask>()
    private val taskHeaders = ConcurrentHashMap<String, Headers>()
    private val taskPlatforms = ConcurrentHashMap<String, String>()
    private val taskTitles = ConcurrentHashMap<String, String>()
    private val taskMediaStoreUris = ConcurrentHashMap<String, android.net.Uri>()

    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    init {
        scope.launch {
            taskDao.getAllFlow().collect { entityList ->
                val persisted = entityList.map { it.toDomain() }
                // Merge with in-memory progress for active downloads
                _tasks.value = persisted.map { task ->
                    runningProgress[task.id] ?: task
                }
            }
        }
    }

    fun enqueue(
        url: String,
        title: String,
        platform: String = "douyin",
        headers: Headers = DOUYIN_HEADERS,
        chunkCount: Int = DEFAULT_CHUNKS,
    ): String {
        val videoId = extractVideoId(url, title)
        val dir = getVideoStorageDir(context)
        val filename = "${sanitizeFilename(title)}_${videoId}.mp4"
        val filePath = File(dir, filename).absolutePath

        val entity = DownloadTaskEntity(
            id = videoId,
            url = url,
            title = title,
            platform = platform,
            filePath = filePath,
            totalSize = 0,
            status = DownloadStatus.QUEUED.name,
            chunkCount = chunkCount,
        )

        scope.launch {
            taskHeaders[videoId] = headers
            taskTitles[videoId] = title
            taskPlatforms[videoId] = platform
            taskDao.insert(entity)
            startDownload(videoId)
        }

        return videoId
    }

    fun pause(taskId: String) {
        pauseFlags[taskId] = true
        runningProgress.remove(taskId)
        scope.launch {
            taskDao.updateStatus(taskId, DownloadStatus.PAUSED.name)
        }
    }

    fun resume(taskId: String) {
        pauseFlags.remove(taskId)
        scope.launch {
            taskDao.updateStatus(taskId, DownloadStatus.QUEUED.name)
            startDownload(taskId)
        }
    }

    suspend fun addCompletedTask(
        taskId: String,
        url: String,
        title: String,
        platform: String = "douyin",
        filePath: String,
        totalSize: Long = 0,
        chunkCount: Int = 1,
    ) {
        val entity = DownloadTaskEntity(
            id = taskId,
            url = url,
            title = title,
            platform = platform,
            filePath = filePath,
            totalSize = totalSize,
            downloadedBytes = totalSize,
            status = DownloadStatus.COMPLETED.name,
            progress = 100f,
            completedTimestamp = System.currentTimeMillis(),
            chunkCount = chunkCount,
        )
        taskDao.insert(entity)

        // Immediately update tasks list to ensure UI sees the change
        val domain = entity.toDomain()
        _tasks.value = (_tasks.value + domain).distinctBy { it.id }
    }

    /**
     * Create a queued task and return its ID. The caller is responsible for
     * calling [updateProgress] during download and [finishTask]/[failTask] when done.
     * Used for downloads that need custom logic (e.g. B站 DASH merge).
     */
    fun createTask(
        url: String,
        title: String,
        platform: String = "douyin",
        fileName: String,
        customId: String? = null,
    ): String {
        val taskId = customId ?: extractVideoId(url, title)
        val dir = getVideoStorageDir(context)
        val filePath = File(dir, fileName).absolutePath

        taskPlatforms[taskId] = platform
        taskTitles[taskId] = title
        val entity = DownloadTaskEntity(
            id = taskId, url = url, title = title, platform = platform,
            filePath = filePath, totalSize = 0, status = DownloadStatus.QUEUED.name, chunkCount = 1,
        )
        scope.launch {
            taskDao.insert(entity)
            val domain = entity.toDomain()
            _tasks.value = (_tasks.value + domain).distinctBy { it.id }
        }
        return taskId
    }

    fun updateProgress(taskId: String, downloaded: Long, total: Long, speed: Long) {
        val prev = runningProgress[taskId]
        val progress = if (total > 0) (downloaded.toFloat() / total * 100).coerceAtMost(100f)
            else prev?.progress ?: 90f
        runningProgress[taskId] = DownloadTask(
            id = taskId,
            title = prev?.title?.ifBlank { taskTitles[taskId] }
                ?: taskTitles[taskId] ?: "",
            platform = prev?.platform?.ifBlank { taskPlatforms[taskId] }
                ?: taskPlatforms[taskId] ?: "",
            filePath = prev?.filePath ?: "",
            url = prev?.url ?: "",
            totalSize = total, downloadedBytes = downloaded,
            status = DownloadStatus.DOWNLOADING, progress = progress,
            speedBytesPerSec = speed, chunkCount = prev?.chunkCount ?: 1,
            createdTimestamp = prev?.createdTimestamp ?: System.currentTimeMillis(),
        )
        emitTasks()
    }

    fun finishTask(taskId: String, filePath: String) {
        scope.launch {
            val progress = runningProgress[taskId]
            runningProgress.remove(taskId)
            if (progress != null && progress.totalSize > 0) {
                taskDao.updateTotalSize(taskId, progress.totalSize)
            }
            // Update filePath to the actual download path (may differ from createTask fileName)
            taskDao.updateFilePath(taskId, filePath)
            taskDao.updateFinished(taskId, DownloadStatus.COMPLETED.name, null, System.currentTimeMillis())
            val entity = taskDao.getById(taskId) ?: return@launch
            runningProgress[taskId] = entity.toDomain().copy(status = DownloadStatus.COMPLETED, progress = 100f)
            emitTasks()
            runningProgress.remove(taskId)
        }
    }

    fun storeMediaStoreUri(taskId: String, uri: android.net.Uri) {
        taskMediaStoreUris[taskId] = uri
    }

    fun failTask(taskId: String, error: String) {
        scope.launch {
            runningProgress.remove(taskId)
            taskDao.updateFinished(taskId, DownloadStatus.FAILED.name, error, System.currentTimeMillis())
            val entity = taskDao.getById(taskId) ?: return@launch
            runningProgress[taskId] = entity.toDomain().copy(status = DownloadStatus.FAILED, progress = 100f)
            emitTasks()
            runningProgress.remove(taskId)
        }
    }

    fun cancel(taskId: String) {
        cancelFlags[taskId] = true
        activeJobs[taskId]?.cancel()
        activeJobs.remove(taskId)
        pauseFlags.remove(taskId)
        runningProgress.remove(taskId)
        taskHeaders.remove(taskId)
        // 同时删除 DB 记录（处理 createTask 手动下载和 enqueue 自动下载）
        scope.launch {
            try { File(taskDao.getById(taskId)?.filePath ?: "").delete() } catch (_: Exception) {}
            taskDao.deleteById(taskId)
        }
    }

    /** 检查任务是否已被取消 */
    fun isCancelled(taskId: String): Boolean = cancelFlags.containsKey(taskId)

    fun clearTerminal() {
        scope.launch {
            taskDao.deleteTerminal()
        }
    }

    fun remove(taskId: String) {
        scope.launch {
            taskDao.deleteById(taskId)
        }
    }

    fun deleteWithFile(taskId: String) {
        // 先取消正在进行的下载
        cancel(taskId)
        scope.launch {
            val entity = taskDao.getById(taskId)
            if (entity != null) {
                val isGallery = "gallery" in taskId
                if (isGallery) {
                    // Delete entire gallery directory (private storage)
                    try { File(entity.filePath).deleteRecursively() } catch (_: Exception) {}
                    // Delete all MediaStore images under this gallery's path
                    try {
                        val title = entity.title.removeSuffix(" (图集)")
                        val safeTitle = sanitizeFilename(title)
                        context.contentResolver.delete(
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                            "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?",
                            arrayOf("Pictures/DouyinGo/$safeTitle/%"))
                        // Also try stored URIs
                        taskMediaStoreUris.remove(taskId)?.let { uri ->
                            context.contentResolver.delete(uri, null, null)
                        }
                    } catch (_: Exception) {}
                } else {
                    // Single video file: delete private + MediaStore
                    try { File(entity.filePath).delete() } catch (_: Exception) {}
                    try {
                        // Use stored URI if available (most reliable)
                        taskMediaStoreUris.remove(taskId)?.let { uri ->
                            context.contentResolver.delete(uri, null, null)
                        }
                        // Fallback: query by display name + path
                        if (taskMediaStoreUris[taskId] == null) {
                            val fileName = entity.filePath.substringAfterLast("/")
                            context.contentResolver.delete(
                                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                                "${MediaStore.Video.Media.DISPLAY_NAME}=? AND ${MediaStore.Video.Media.RELATIVE_PATH}=?",
                                arrayOf(fileName, "Movies/DouyinGo/"))
                        }
                    } catch (_: Exception) {}
                }
            }
            taskDao.deleteById(taskId)
        }
    }

    private fun startDownload(taskId: String) {
        if (activeJobs.containsKey(taskId)) return

        val job = scope.launch {
            semaphore.withPermit {
                if (cancelFlags.containsKey(taskId)) return@withPermit

                try {
                    val entity = taskDao.getById(taskId) ?: return@withPermit
                    if (entity.status == DownloadStatus.COMPLETED.name) return@withPermit

                    taskDao.updateStatus(taskId, DownloadStatus.DOWNLOADING.name)

                    val destFile = File(entity.filePath)
                    if (destFile.exists() && destFile.length() > 0) {
                        persistCompleted(taskId, entity.filePath)
                        return@withPermit
                    }

                    val chunkedDownloader = ChunkedDownloader(
                        client = downloadClient,
                        chunkCount = entity.chunkCount,
                    )

                    chunkedDownloader.download(
                        url = entity.url,
                        destination = destFile,
                        headers = taskHeaders[taskId] ?: DOUYIN_HEADERS,
                        onProgress = { downloaded, total, speed ->
                            val progress = if (total > 0) {
                                (downloaded.toFloat() / total * 100).coerceAtMost(100f)
                            } else 0f

                            // Update in-memory progress only — no DB writes during download
                            val size = if (total > 0 && entity.totalSize == 0L) total else entity.totalSize
                            runningProgress[taskId] = DownloadTask(
                                id = taskId,
                                url = entity.url,
                                title = entity.title,
                                platform = entity.platform,
                                filePath = entity.filePath,
                                totalSize = size,
                                downloadedBytes = downloaded,
                                status = DownloadStatus.DOWNLOADING,
                                progress = progress,
                                speedBytesPerSec = speed,
                                chunkCount = entity.chunkCount,
                            )
                            emitTasks()

                            if (pauseFlags.containsKey(taskId)) {
                                throw CancellationException("Paused by user")
                            }
                            if (cancelFlags.containsKey(taskId)) {
                                throw CancellationException("Cancelled by user")
                            }
                        },
                    )

                    // Success
                    persistCompleted(taskId, entity.filePath)
                    copyToGallery(destFile, entity.title, taskId)
                    Log.d(TAG, "Download completed: $taskId -> ${entity.filePath}")

                } catch (e: CancellationException) {
                    if (cancelFlags.containsKey(taskId)) {
                        cancelFlags.remove(taskId)
                        pauseFlags.remove(taskId)
                        runningProgress.remove(taskId)
                        try {
                            File(taskDao.getById(taskId)?.filePath ?: "").delete()
                        } catch (_: Exception) {}
                        taskDao.deleteById(taskId)
                    }
                    // Pause: status already set by pause(), runningProgress already cleared
                } catch (e: Exception) {
                    Log.e(TAG, "Download failed: $taskId", e)
                    runningProgress.remove(taskId)
                    taskDao.updateFinished(
                        taskId,
                        DownloadStatus.FAILED.name,
                        e.message ?: "未知错误",
                        System.currentTimeMillis(),
                    )
                } finally {
                    activeJobs.remove(taskId)
                }
            }
        }
        activeJobs[taskId] = job
    }

    private suspend fun persistCompleted(taskId: String, filePath: String) {
        val progress = runningProgress.remove(taskId)
        cancelFlags.remove(taskId)
        pauseFlags.remove(taskId)
        taskHeaders.remove(taskId)
        // Persist file size so it shows in completed tasks
        if (progress != null && progress.totalSize > 0) {
            taskDao.updateTotalSize(taskId, progress.totalSize)
        }
        taskDao.updateFinished(
            taskId,
            DownloadStatus.COMPLETED.name,
            null,
            System.currentTimeMillis(),
        )
    }

    private fun emitTasks() {
        // Merge running progress into the persisted list
        val persisted = _tasks.value.filter { runningProgress[it.id] == null }
        val active = runningProgress.values.toList()
        _tasks.value = persisted + active
    }

    private fun copyToGallery(file: java.io.File, title: String, taskId: String) {
        try {
            val safeTitle = sanitizeFilename(title)
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, "${safeTitle}.mp4")
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/DouyinGo")
            }
            val uri = context.contentResolver.insert(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values
            ) ?: return

            context.contentResolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { it.copyTo(out) }
            }
            taskMediaStoreUris[taskId] = uri
        } catch (e: Exception) {
            Log.w(TAG, "Failed to copy video to gallery: ${e.message}")
        }
    }

    private fun extractVideoId(url: String, title: String): String {
        // Try Bilibili BV ID first
        val bvRegex = Regex("""BV[a-zA-Z0-9]{10}""")
        bvRegex.find(url)?.value?.let { return it }

        // Then Douyin video/note ID
        val dyRegex = Regex("""(?:video|note)/(\d+)""")
        dyRegex.find(url)?.groupValues?.get(1)?.let { return it }

        return url.hashCode().toString()
    }
}

fun DownloadTaskEntity.toDomain(): DownloadTask = DownloadTask(
    id = id,
    url = url,
    title = title,
    platform = platform,
    filePath = filePath,
    totalSize = totalSize,
    downloadedBytes = downloadedBytes,
    status = try { DownloadStatus.valueOf(status) } catch (_: Exception) { DownloadStatus.PENDING },
    progress = progress,
    speedBytesPerSec = speedBytesPerSec,
    errorMessage = errorMessage,
    createdTimestamp = createdTimestamp,
    completedTimestamp = completedTimestamp,
    chunkCount = chunkCount,
)
