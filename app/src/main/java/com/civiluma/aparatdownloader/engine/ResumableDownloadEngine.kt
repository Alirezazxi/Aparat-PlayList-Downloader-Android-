package com.civiluma.aparatdownloader.engine

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import androidx.documentfile.provider.DocumentFile
import com.civiluma.aparatdownloader.model.AppSettings
import com.civiluma.aparatdownloader.model.CollisionPolicy
import com.civiluma.aparatdownloader.model.DownloadCheckpoint
import com.civiluma.aparatdownloader.model.DownloadTaskItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.min

class ResumableDownloadEngine(
    private val context: Context
) {
    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"
        private const val BUFFER_SIZE = 32 * 1024
    }

    data class ProgressUpdate(
        val downloadedBytes: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long,
        val etaSeconds: Long
    )

    fun resolveBaseOutputDir(settings: AppSettings): File {
        val publicDownloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val appDir = File(publicDownloads, "AparatDownloader")
        if (!appDir.exists()) {
            appDir.mkdirs()
        }
        return if (appDir.exists() && appDir.canWrite()) {
            appDir
        } else {
            val fallback = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "AparatDownloader")
            if (!fallback.exists()) fallback.mkdirs()
            fallback
        }
    }

    fun getAvailableDiskBytes(dir: File): Long {
        return try {
            val stat = StatFs(dir.absolutePath)
            stat.availableBytes
        } catch (_: Exception) {
            Long.MAX_VALUE
        }
    }

    suspend fun downloadTask(
        task: DownloadTaskItem,
        settings: AppSettings,
        shouldPause: () -> Boolean,
        onProgress: (ProgressUpdate) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val baseDir = resolveBaseOutputDir(settings)
            val targetDir = if (task.destinationRelativeSubdir.isNotBlank()) {
                File(baseDir, FileIntegrityValidator.sanitizeFileName(task.destinationRelativeSubdir)).apply {
                    if (!exists()) mkdirs()
                }
            } else {
                baseDir
            }

            val ext = if (task.downloadUrl.contains(".m3u8", ignoreCase = true)) "mp4" else "mp4"
            val baseName = FileIntegrityValidator.sanitizeFileName(task.title)
            val rawTargetFile = File(targetDir, "$baseName.$ext")
            val resolvedTarget = FileIntegrityValidator.resolveCollisionFile(rawTargetFile, settings.collisionPolicy)
                ?: return@withContext Result.success("SKIPPED:${rawTargetFile.absolutePath}")

            val partFile = File(targetDir, "${resolvedTarget.name}.part")
            val stateFile = File(targetDir, "${resolvedTarget.name}.part.state.json")

            var attempt = 0
            val maxRetries = settings.maxRetries.coerceIn(0, 10)
            var lastError: Throwable? = null

            while (attempt <= maxRetries) {
                if (!coroutineContext.isActive || shouldPause()) {
                    throw CancellationException("Paused or canceled by user")
                }

                try {
                    val resultPath = executeSingleTransfer(
                        task = task,
                        settings = settings,
                        targetDir = targetDir,
                        resolvedTarget = resolvedTarget,
                        partFile = partFile,
                        stateFile = stateFile,
                        shouldPause = shouldPause,
                        onProgress = onProgress
                    )

                    // Mirror to user-chosen SAF tree if configured
                    settings.customTreeUri?.let { treeUriStr ->
                        mirrorFileToSafTree(
                            treeUriStr = treeUriStr,
                            subdir = task.destinationRelativeSubdir,
                            sourceFile = File(resultPath),
                            policy = settings.collisionPolicy
                        )
                    }

                    return@withContext Result.success(resultPath)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    lastError = t
                    attempt++
                    if (attempt > maxRetries) break
                    val backoffMs = (settings.retryDelaySeconds.coerceAtLeast(1) * 1000L) * (1L shl min(attempt - 1, 4))
                    delay(backoffMs)
                }
            }

            Result.failure(lastError ?: IllegalStateException("Download failed"))
        } catch (ce: CancellationException) {
            Result.failure(ce)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private suspend fun executeSingleTransfer(
        task: DownloadTaskItem,
        settings: AppSettings,
        targetDir: File,
        resolvedTarget: File,
        partFile: File,
        stateFile: File,
        shouldPause: () -> Boolean,
        onProgress: (ProgressUpdate) -> Unit
    ): String {
        val existingCheckpoint = loadCheckpoint(stateFile)
        var offset = if (partFile.exists()) partFile.length() else 0L

        // Verify checkpoint consistency before requesting Range
        if (existingCheckpoint != null && existingCheckpoint.url != task.downloadUrl) {
            // Different source URL -> clean restart
            partFile.delete()
            stateFile.delete()
            offset = 0L
        }

        val timeoutMs = settings.timeoutSeconds.coerceIn(10, 120) * 1000
        val conn = (URL(task.downloadUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Referer", "https://www.aparat.com/")
            if (offset > 0L) {
                setRequestProperty("Range", "bytes=$offset-")
                existingCheckpoint?.eTag?.let { setRequestProperty("If-Range", it) }
            }
        }

        try {
            val code = conn.responseCode
            val serverETag = conn.getHeaderField("ETag")
            val serverLastMod = conn.getHeaderField("Last-Modified")
            val acceptRanges = conn.getHeaderField("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true
            val contentRange = conn.getHeaderField("Content-Range")

            var appendMode = false
            var totalBytes = -1L

            when {
                offset > 0L && code == HttpURLConnection.HTTP_PARTIAL -> {
                    // 206 Partial Content: validate Content-Range and ETag/Last-Modified
                    val rangeOk = FileIntegrityValidator.isValidContentRange(contentRange, offset)
                    val validatorMatches = (existingCheckpoint?.eTag == null || serverETag == null || existingCheckpoint.eTag == serverETag) &&
                        (existingCheckpoint?.lastModified == null || serverLastMod == null || existingCheckpoint.lastModified == serverLastMod)

                    if (rangeOk && validatorMatches) {
                        appendMode = true
                        totalBytes = parseTotalFromContentRange(contentRange)
                            ?: (offset + conn.contentLengthLong).takeIf { conn.contentLengthLong > 0 } ?: -1L
                    } else {
                        // Server returned mismatched range or changed file -> safe restart
                        partFile.delete()
                        offset = 0L
                        appendMode = false
                        totalBytes = conn.contentLengthLong
                    }
                }
                code == HttpURLConnection.HTTP_OK -> {
                    // Server ignored Range or offset == 0 -> safe restart from 0
                    if (offset > 0L) {
                        partFile.delete()
                        offset = 0L
                    }
                    appendMode = false
                    totalBytes = conn.contentLengthLong
                }
                code == 416 && offset > 0L -> {
                    // Range Not Satisfiable: check if file is already complete
                    val expected = existingCheckpoint?.expectedBytes ?: -1L
                    if (expected > 0L && offset == expected) {
                        val (ok, msg) = FileIntegrityValidator.validateCompletedPart(partFile, expected, false)
                        if (ok) {
                            promotePartFile(partFile, resolvedTarget, stateFile)
                            return resolvedTarget.absolutePath
                        } else {
                            throw IllegalStateException(msg)
                        }
                    }
                    partFile.delete()
                    stateFile.delete()
                    throw IllegalStateException("HTTP 416 Range Not Satisfiable; reset for clean retry")
                }
                else -> throw IllegalStateException("HTTP $code from media server")
            }

            if (totalBytes > 0L) {
                val needed = (totalBytes - offset).coerceAtLeast(0L)
                val avail = getAvailableDiskBytes(targetDir)
                if (needed > avail) {
                    throw IllegalStateException("Insufficient storage space")
                }
            }

            var downloaded = offset
            val buffer = ByteArray(BUFFER_SIZE)
            var lastTickTime = System.currentTimeMillis()
            var bytesSinceTick = 0L
            var lastSaveTime = lastTickTime

            RandomAccessFile(partFile, "rw").use { raf ->
                if (appendMode) {
                    raf.seek(offset)
                } else {
                    raf.setLength(0L)
                    raf.seek(0L)
                }

                conn.inputStream.use { input ->
                    val maxBytesPerSec = if (settings.speedLimitKbps > 0) settings.speedLimitKbps * 1024L else 0L
                    var windowStart = System.currentTimeMillis()
                    var windowBytes = 0L

                    while (true) {
                        if (shouldPause()) {
                            saveCheckpoint(
                                stateFile,
                                DownloadCheckpoint(
                                    videoHash = task.videoHash,
                                    url = task.downloadUrl,
                                    destinationPath = resolvedTarget.absolutePath,
                                    partPath = partFile.absolutePath,
                                    expectedBytes = totalBytes,
                                    downloadedBytes = downloaded,
                                    eTag = serverETag,
                                    lastModified = serverLastMod,
                                    acceptRanges = acceptRanges,
                                    updatedAtEpochMs = System.currentTimeMillis()
                                )
                            )
                            throw CancellationException("Paused by user")
                        }

                        val read = input.read(buffer)
                        if (read == -1) break
                        raf.write(buffer, 0, read)
                        downloaded += read
                        bytesSinceTick += read
                        windowBytes += read

                        val now = System.currentTimeMillis()
                        if (maxBytesPerSec > 0L) {
                            val elapsedMs = (now - windowStart).coerceAtLeast(1L)
                            val expectedMs = (windowBytes * 1000L) / maxBytesPerSec
                            if (expectedMs > elapsedMs) {
                                delay(expectedMs - elapsedMs)
                            }
                            if (now - windowStart >= 1000L) {
                                windowStart = System.currentTimeMillis()
                                windowBytes = 0L
                            }
                        }

                        val dt = now - lastTickTime
                        if (dt >= 350L) {
                            val speed = (bytesSinceTick * 1000L) / dt.coerceAtLeast(1L)
                            val remaining = if (totalBytes > downloaded && speed > 0L) {
                                (totalBytes - downloaded) / speed
                            } else -1L
                            onProgress(ProgressUpdate(downloaded, totalBytes, speed, remaining))
                            lastTickTime = now
                            bytesSinceTick = 0L
                        }

                        if (now - lastSaveTime >= 1500L) {
                            saveCheckpoint(
                                stateFile,
                                DownloadCheckpoint(
                                    videoHash = task.videoHash,
                                    url = task.downloadUrl,
                                    destinationPath = resolvedTarget.absolutePath,
                                    partPath = partFile.absolutePath,
                                    expectedBytes = totalBytes,
                                    downloadedBytes = downloaded,
                                    eTag = serverETag,
                                    lastModified = serverLastMod,
                                    acceptRanges = acceptRanges,
                                    updatedAtEpochMs = now
                                )
                            )
                            lastSaveTime = now
                        }
                    }
                }
            }

            onProgress(ProgressUpdate(downloaded, totalBytes, 0L, 0L))

            val (valid, reason) = FileIntegrityValidator.validateCompletedPart(partFile, totalBytes, isHls = false)
            if (!valid) {
                throw IllegalStateException(reason)
            }

            promotePartFile(partFile, resolvedTarget, stateFile)
            return resolvedTarget.absolutePath
        } finally {
            conn.disconnect()
        }
    }

    private fun promotePartFile(partFile: File, targetFile: File, stateFile: File) {
        if (targetFile.exists()) {
            targetFile.delete()
        }
        val renamed = partFile.renameTo(targetFile)
        if (!renamed) {
            FileInputStream(partFile).use { input ->
                FileOutputStream(targetFile).use { output ->
                    input.copyTo(output)
                }
            }
            partFile.delete()
        }
        stateFile.delete()
    }

    private fun parseTotalFromContentRange(header: String?): Long? {
        if (header.isNullOrBlank()) return null
        val slashIdx = header.lastIndexOf('/')
        if (slashIdx < 0) return null
        return header.substring(slashIdx + 1).trim().toLongOrNull()
    }

    private fun saveCheckpoint(file: File, cp: DownloadCheckpoint) {
        runCatching {
            val obj = JSONObject().apply {
                put("videoHash", cp.videoHash)
                put("url", cp.url)
                put("destinationPath", cp.destinationPath)
                put("partPath", cp.partPath)
                put("expectedBytes", cp.expectedBytes)
                put("downloadedBytes", cp.downloadedBytes)
                put("eTag", cp.eTag ?: "")
                put("lastModified", cp.lastModified ?: "")
                put("acceptRanges", cp.acceptRanges)
                put("updatedAtEpochMs", cp.updatedAtEpochMs)
            }
            file.writeText(obj.toString())
        }
    }

    private fun loadCheckpoint(file: File): DownloadCheckpoint? {
        if (!file.exists()) return null
        return runCatching {
            val obj = JSONObject(file.readText())
            DownloadCheckpoint(
                videoHash = obj.optString("videoHash"),
                url = obj.optString("url"),
                destinationPath = obj.optString("destinationPath"),
                partPath = obj.optString("partPath"),
                expectedBytes = obj.optLong("expectedBytes", -1L),
                downloadedBytes = obj.optLong("downloadedBytes", 0L),
                eTag = obj.optString("eTag").takeIf { it.isNotBlank() },
                lastModified = obj.optString("lastModified").takeIf { it.isNotBlank() },
                acceptRanges = obj.optBoolean("acceptRanges", false),
                updatedAtEpochMs = obj.optLong("updatedAtEpochMs", 0L)
            )
        }.getOrNull()
    }

    private fun mirrorFileToSafTree(
        treeUriStr: String,
        subdir: String,
        sourceFile: File,
        policy: CollisionPolicy
    ) {
        runCatching {
            val treeUri = Uri.parse(treeUriStr)
            var dirDoc = DocumentFile.fromTreeUri(context, treeUri) ?: return
            if (subdir.isNotBlank()) {
                val safeSub = FileIntegrityValidator.sanitizeFileName(subdir)
                dirDoc = dirDoc.findFile(safeSub) ?: dirDoc.createDirectory(safeSub) ?: dirDoc
            }
            val existing = dirDoc.findFile(sourceFile.name)
            if (existing != null) {
                when (policy) {
                    CollisionPolicy.SKIP -> return
                    CollisionPolicy.OVERWRITE -> existing.delete()
                    CollisionPolicy.AUTO_RENAME, CollisionPolicy.ASK -> {
                        // DocumentFile createFile auto-suffixes duplicates
                    }
                }
            }
            val destDoc = dirDoc.createFile("video/mp4", sourceFile.name) ?: return
            context.contentResolver.openOutputStream(destDoc.uri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out)
                }
            }
        }
    }
}
