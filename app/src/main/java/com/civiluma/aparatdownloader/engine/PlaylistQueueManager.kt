package com.civiluma.aparatdownloader.engine

import com.civiluma.aparatdownloader.extraction.AparatExtractor
import com.civiluma.aparatdownloader.model.AppSettings
import com.civiluma.aparatdownloader.model.DownloadStatus
import com.civiluma.aparatdownloader.model.DownloadTaskItem
import com.civiluma.aparatdownloader.model.QualityFallbackPrompt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class PlaylistQueueManager(
    private val extractor: AparatExtractor,
    private val downloadEngine: ResumableDownloadEngine,
    private val scope: CoroutineScope
) {
    private val _tasks = MutableStateFlow<List<DownloadTaskItem>>(emptyList())
    val tasks: StateFlow<List<DownloadTaskItem>> = _tasks.asStateFlow()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _fallbackPrompt = MutableStateFlow<QualityFallbackPrompt?>(null)
    val fallbackPrompt: StateFlow<QualityFallbackPrompt?> = _fallbackPrompt.asStateFlow()

    private val pausedIds = ConcurrentHashMap.newKeySet<String>()
    private val canceledIds = ConcurrentHashMap.newKeySet<String>()
    private var queuePaused = false
    private var confirmApplyAllPlaylistFallback: Boolean? = null
    private var pendingFallbackDeferred: CompletableDeferred<Boolean>? = null
    private var runnerJob: Job? = null

    fun setQueue(newTasks: List<DownloadTaskItem>) {
        pausedIds.clear()
        canceledIds.clear()
        queuePaused = false
        confirmApplyAllPlaylistFallback = null
        _tasks.value = newTasks
    }

    fun startQueue(settings: AppSettings) {
        if (runnerJob?.isActive == true) return
        queuePaused = false
        _isRunning.value = true

        runnerJob = scope.launch {
            try {
                while (true) {
                    if (queuePaused) break
                    val currentList = _tasks.value
                    val nextTask = currentList.firstOrNull {
                        it.status == DownloadStatus.QUEUED && !pausedIds.contains(it.id) && !canceledIds.contains(it.id)
                    } ?: break

                    processSingleTask(nextTask, settings)
                }
            } finally {
                _isRunning.value = false
            }
        }
    }

    fun pauseQueue() {
        queuePaused = true
        _tasks.value = _tasks.value.map {
            if (it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.ANALYZING) {
                it.copy(status = DownloadStatus.PAUSED, speedBytesPerSec = 0L)
            } else it
        }
    }

    fun resumeQueue(settings: AppSettings) {
        queuePaused = false
        pausedIds.clear()
        _tasks.value = _tasks.value.map {
            if (it.status == DownloadStatus.PAUSED) it.copy(status = DownloadStatus.QUEUED) else it
        }
        startQueue(settings)
    }

    fun pauseItem(taskId: String) {
        pausedIds.add(taskId)
        updateTask(taskId) {
            if (it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED) {
                it.copy(status = DownloadStatus.PAUSED, speedBytesPerSec = 0L)
            } else it
        }
    }

    fun resumeItem(taskId: String, settings: AppSettings) {
        pausedIds.remove(taskId)
        updateTask(taskId) {
            if (it.status == DownloadStatus.PAUSED || it.status == DownloadStatus.FAILED) {
                it.copy(status = DownloadStatus.QUEUED, errorMessage = "")
            } else it
        }
        startQueue(settings)
    }

    fun cancelItem(taskId: String) {
        canceledIds.add(taskId)
        updateTask(taskId) { it.copy(status = DownloadStatus.CANCELED, speedBytesPerSec = 0L) }
    }

    fun cancelAll() {
        queuePaused = true
        _tasks.value.forEach { canceledIds.add(it.id) }
        _tasks.value = _tasks.value.map {
            if (it.status != DownloadStatus.COMPLETED) {
                it.copy(status = DownloadStatus.CANCELED, speedBytesPerSec = 0L)
            } else it
        }
        pendingFallbackDeferred?.complete(false)
        _fallbackPrompt.value = null
    }

    fun retryFailedOnly(settings: AppSettings) {
        _tasks.value = _tasks.value.map {
            if (it.status == DownloadStatus.FAILED) {
                canceledIds.remove(it.id)
                pausedIds.remove(it.id)
                it.copy(status = DownloadStatus.QUEUED, errorMessage = "")
            } else it
        }
        startQueue(settings)
    }

    fun respondToFallbackPrompt(allowFallbackForPlaylist: Boolean) {
        confirmApplyAllPlaylistFallback = allowFallbackForPlaylist
        _fallbackPrompt.value = null
        pendingFallbackDeferred?.complete(allowFallbackForPlaylist)
        pendingFallbackDeferred = null
    }

    private suspend fun processSingleTask(task: DownloadTaskItem, settings: AppSettings) {
        try {
            updateTask(task.id) { it.copy(status = DownloadStatus.ANALYZING, errorMessage = "") }

            val qualities = if (task.availableQualities.isNotEmpty()) {
                task.availableQualities
            } else {
                extractor.fetchVideoMetadata(task.videoHash, probeSizes = false).qualities
            }

            if (qualities.isEmpty()) {
                updateTask(task.id) {
                    it.copy(status = DownloadStatus.FAILED, errorMessage = "No downloadable streams found")
                }
                return
            }

            val (chosen, exactMatch) = AparatExtractor.selectBestQuality(qualities, task.preferredQuality)
            if (chosen == null) {
                updateTask(task.id) {
                    it.copy(status = DownloadStatus.FAILED, errorMessage = "No compatible quality available")
                }
                return
            }

            if (!exactMatch && task.isPlaylistItem) {
                val cachedDecision = confirmApplyAllPlaylistFallback
                val proceed = if (cachedDecision != null) {
                    cachedDecision
                } else {
                    val remaining = _tasks.value.count {
                        it.status == DownloadStatus.QUEUED && it.id != task.id
                    }
                    val deferred = CompletableDeferred<Boolean>()
                    pendingFallbackDeferred = deferred
                    _fallbackPrompt.value = QualityFallbackPrompt(
                        taskId = task.id,
                        videoTitle = task.title,
                        requestedQuality = task.preferredQuality,
                        fallbackQuality = chosen,
                        remainingCount = remaining
                    )
                    deferred.await()
                }

                if (!proceed) {
                    updateTask(task.id) {
                        it.copy(status = DownloadStatus.SKIPPED, errorMessage = "Preferred quality unavailable")
                    }
                    return
                }
            }

            val updatedTask = task.copy(
                selectedQuality = chosen.profile,
                downloadUrl = chosen.url,
                availableQualities = qualities,
                status = DownloadStatus.DOWNLOADING
            )
            updateTask(task.id) { updatedTask }

            val result = downloadEngine.downloadTask(
                task = updatedTask,
                settings = settings,
                shouldPause = { queuePaused || pausedIds.contains(task.id) || canceledIds.contains(task.id) },
                onProgress = { prog ->
                    updateTask(task.id) { cur ->
                        cur.copy(
                            downloadedBytes = prog.downloadedBytes,
                            totalBytes = if (prog.totalBytes > 0) prog.totalBytes else cur.totalBytes,
                            speedBytesPerSec = prog.speedBytesPerSec,
                            etaSeconds = prog.etaSeconds
                        )
                    }
                }
            )

            result.fold(
                onSuccess = { path ->
                    val status = if (path.startsWith("SKIPPED:")) DownloadStatus.SKIPPED else DownloadStatus.COMPLETED
                    updateTask(task.id) {
                        it.copy(
                            status = status,
                            speedBytesPerSec = 0L,
                            etaSeconds = 0L
                        )
                    }
                },
                onFailure = { err ->
                    if (err is CancellationException) {
                        val nextStatus = when {
                            canceledIds.contains(task.id) -> DownloadStatus.CANCELED
                            else -> DownloadStatus.PAUSED
                        }
                        updateTask(task.id) { it.copy(status = nextStatus, speedBytesPerSec = 0L) }
                    } else {
                        updateTask(task.id) {
                            it.copy(
                                status = DownloadStatus.FAILED,
                                speedBytesPerSec = 0L,
                                errorMessage = err.message ?: "Download error"
                            )
                        }
                    }
                }
            )
        } catch (ce: CancellationException) {
            updateTask(task.id) {
                it.copy(
                    status = if (canceledIds.contains(task.id)) DownloadStatus.CANCELED else DownloadStatus.PAUSED,
                    speedBytesPerSec = 0L
                )
            }
        } catch (t: Throwable) {
            updateTask(task.id) {
                it.copy(
                    status = DownloadStatus.FAILED,
                    speedBytesPerSec = 0L,
                    errorMessage = t.message ?: "Unexpected error"
                )
            }
        }
    }

    private fun updateTask(taskId: String, transform: (DownloadTaskItem) -> DownloadTaskItem) {
        _tasks.value = _tasks.value.map { if (it.id == taskId) transform(it) else it }
    }
}
