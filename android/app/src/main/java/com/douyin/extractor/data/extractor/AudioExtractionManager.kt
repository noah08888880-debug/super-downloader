package com.douyin.extractor.data.extractor

import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import android.util.Log
import com.douyin.extractor.data.local.AudioExtractionEntity
import com.douyin.extractor.data.local.dao.AudioExtractionDao
import com.douyin.extractor.data.local.toDomain
import com.douyin.extractor.data.repository.AudioRepository
import com.douyin.extractor.domain.model.ExtractionStatus
import com.douyin.extractor.domain.model.ExtractionTask
import com.douyin.extractor.util.getAudioStorageDir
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
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AudioExtractionManager @Inject constructor(
    private val extractionDao: AudioExtractionDao,
    private val audioRepo: AudioRepository,
    @ApplicationContext private val context: Context,
) {
    companion object {
        private const val TAG = "AudioExtractionManager"
        private const val MAX_CONCURRENT = 1
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val semaphore = Semaphore(MAX_CONCURRENT)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val cancelFlags = ConcurrentHashMap<String, Boolean>()
    private val runningProgress = ConcurrentHashMap<String, ExtractionTask>()
    private val taskMediaStoreUris = ConcurrentHashMap<String, android.net.Uri>()

    private val _tasks = MutableStateFlow<List<ExtractionTask>>(emptyList())
    val tasks: StateFlow<List<ExtractionTask>> = _tasks.asStateFlow()

    init {
        scope.launch {
            extractionDao.getAllFlow().collect { entityList ->
                val persisted = entityList.map { it.toDomain() }
                _tasks.value = persisted.map { task ->
                    runningProgress[task.id] ?: task
                }
            }
        }
    }

    fun enqueue(videoId: String, videoTitle: String, videoFilePath: String): String {
        // 用私有目录作为内部标记路径，提取成功后会额外写入公开 Music 目录
        val dir = getAudioStorageDir(context)
        val filename = "${sanitizeFilename(videoTitle)}_${videoId}.m4a"
        val audioFilePath = File(dir, filename).absolutePath

        val entity = AudioExtractionEntity(
            id = videoId,
            videoTitle = videoTitle,
            videoFilePath = videoFilePath,
            audioFilePath = audioFilePath,
            status = ExtractionStatus.QUEUED.name,
        )

        scope.launch {
            extractionDao.insert(entity)
            startExtraction(videoId)
        }

        return videoId
    }

    fun enqueueBatch(videos: List<Triple<String, String, String>>) {
        for ((id, title, path) in videos) {
            enqueue(id, title, path)
        }
    }

    fun cancel(taskId: String) {
        cancelFlags[taskId] = true
        activeJobs[taskId]?.cancel()
        activeJobs.remove(taskId)
        runningProgress.remove(taskId)
        scope.launch {
            extractionDao.deleteById(taskId)
        }
    }

    fun remove(taskId: String) {
        runningProgress.remove(taskId)
        scope.launch {
            extractionDao.deleteById(taskId)
        }
    }

    fun deleteWithFile(taskId: String) {
        cancel(taskId)
        scope.launch {
            val entity = extractionDao.getById(taskId)
            if (entity != null) {
                try { File(entity.audioFilePath).delete() } catch (_: Exception) {}
                // 同时删除 MediaStore 公开副本
                taskMediaStoreUris.remove(taskId)?.let { uri ->
                    try { context.contentResolver.delete(uri, null, null) } catch (_: Exception) {}
                }
            }
            extractionDao.deleteById(taskId)
        }
    }

    fun deleteSelected(ids: Set<String>) {
        ids.forEach { remove(it) }
    }

    fun deleteSelectedWithFiles(ids: Set<String>) {
        ids.forEach { deleteWithFile(it) }
    }

    fun clearTerminal() {
        scope.launch {
            extractionDao.deleteTerminal()
        }
    }

    private fun startExtraction(taskId: String) {
        if (activeJobs.containsKey(taskId)) return

        val job = scope.launch {
            semaphore.withPermit {
                if (cancelFlags.containsKey(taskId)) return@withPermit

                try {
                    val entity = extractionDao.getById(taskId) ?: return@withPermit
                    if (entity.status == ExtractionStatus.COMPLETED.name) return@withPermit

                    // 已存在有效输出文件则跳过
                    val outputFile = File(entity.audioFilePath)
                    if (outputFile.exists() && outputFile.length() > 0) {
                        val info = audioRepo.getAudioInfo(outputFile)
                        extractionDao.updateAudioInfo(taskId, info.durationSeconds, info.sizeBytes)
                        extractionDao.updateFinished(
                            taskId, ExtractionStatus.COMPLETED.name, null, System.currentTimeMillis()
                        )
                        emitTasks()
                        return@withPermit
                    }

                    extractionDao.updateStatus(taskId, ExtractionStatus.EXTRACTING.name)
                    runningProgress[taskId] = ExtractionTask(
                        id = taskId,
                        videoTitle = entity.videoTitle,
                        videoFilePath = entity.videoFilePath,
                        audioFilePath = entity.audioFilePath,
                        status = ExtractionStatus.EXTRACTING,
                        progress = 0.5f,
                    )
                    emitTasks()

                    val videoFile = File(entity.videoFilePath)
                    if (!videoFile.exists()) {
                        throw IllegalStateException("视频文件不存在")
                    }

                    val extractedFile = audioRepo.extractAudio(videoFile)

                    // 复制到私有标记目录
                    val destFile = File(entity.audioFilePath)
                    if (extractedFile.absolutePath != destFile.absolutePath) {
                        destFile.parentFile?.mkdirs()
                        extractedFile.copyTo(destFile, overwrite = true)
                        extractedFile.delete()
                    }

                    if (cancelFlags.containsKey(taskId)) {
                        destFile.delete()
                        extractionDao.deleteById(taskId)
                        runningProgress.remove(taskId)
                        cancelFlags.remove(taskId)
                        emitTasks()
                        return@withPermit
                    }

                    // 写入公开 Music/DouyinGo 目录（文件管理器可见）
                    copyToMusicDirectory(destFile, entity.videoTitle, taskId)

                    val info = audioRepo.getAudioInfo(destFile)
                    extractionDao.updateAudioInfo(taskId, info.durationSeconds, info.sizeBytes)
                    extractionDao.updateFinished(
                        taskId, ExtractionStatus.COMPLETED.name, null, System.currentTimeMillis()
                    )

                    runningProgress.remove(taskId)
                    emitTasks()
                    Log.d(TAG, "Extraction completed: $taskId -> ${entity.audioFilePath}")

                } catch (e: CancellationException) {
                    if (cancelFlags.containsKey(taskId)) {
                        cancelFlags.remove(taskId)
                        runningProgress.remove(taskId)
                        try {
                            File(extractionDao.getById(taskId)?.audioFilePath ?: "").delete()
                        } catch (_: Exception) {}
                        extractionDao.deleteById(taskId)
                        emitTasks()
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Extraction failed: $taskId", e)
                    runningProgress.remove(taskId)
                    extractionDao.updateFinished(
                        taskId,
                        ExtractionStatus.FAILED.name,
                        e.message ?: "未知错误",
                        System.currentTimeMillis(),
                    )
                    emitTasks()
                } finally {
                    activeJobs.remove(taskId)
                }
            }
        }
        activeJobs[taskId] = job
    }

    private fun copyToMusicDirectory(file: File, title: String, taskId: String) {
        try {
            val safeTitle = sanitizeFilename(title)
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, "${safeTitle}.m4a")
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
                put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/DouyinGo")
            }
            val uri = context.contentResolver.insert(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values
            ) ?: return

            context.contentResolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { it.copyTo(out) }
            }
            taskMediaStoreUris[taskId] = uri
        } catch (e: Exception) {
            Log.w(TAG, "Failed to copy audio to Music directory: ${e.message}")
        }
    }

    private fun emitTasks() {
        val persisted = _tasks.value.filter { runningProgress[it.id] == null }
        val active = runningProgress.values.toList()
        _tasks.value = persisted + active
    }
}
