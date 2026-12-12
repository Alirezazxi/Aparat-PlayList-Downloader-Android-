package com.civiluma.aparatdownloader.model

enum class UrlKind {
    VIDEO,
    PLAYLIST,
    UNKNOWN
}

data class ParsedAparatUrl(
    val originalUrl: String,
    val kind: UrlKind,
    val videoHash: String? = null,
    val playlistId: String? = null,
    val canonicalUrl: String = ""
)

data class VideoQualityOption(
    val profile: String,       // e.g., "1080p", "720p", "480p", "360p", "240p", "144p"
    val resolutionHeight: Int, // e.g., 1080
    val format: String,        // "mp4" or "m3u8"
    val url: String,
    val backupUrls: List<String> = emptyList(),
    val estimatedBytes: Long? = null,
    val isHls: Boolean = false
)

data class VideoMetadata(
    val videoHash: String,
    val title: String,
    val author: String = "",
    val durationSeconds: Int = 0,
    val thumbnailUrl: String = "",
    val qualities: List<VideoQualityOption> = emptyList()
)

data class PlaylistItemSummary(
    val index: Int,
    val videoHash: String,
    val title: String,
    val durationSeconds: Int = 0,
    val thumbnailUrl: String = ""
)

data class PlaylistMetadata(
    val playlistId: String,
    val title: String,
    val items: List<PlaylistItemSummary> = emptyList()
)

enum class DownloadStatus {
    QUEUED,
    ANALYZING,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELED,
    SKIPPED
}

enum class CollisionPolicy {
    AUTO_RENAME,
    OVERWRITE,
    SKIP,
    ASK
}

enum class AppLanguage {
    FA,
    EN
}

enum class AppFontChoice {
    GOHAR,
    IRAN_NASTALIQ,
    CLASSIC_SERIF
}

data class AppSettings(
    val language: AppLanguage = AppLanguage.FA,
    val isDarkTheme: Boolean = false,
    val fontChoice: AppFontChoice = AppFontChoice.GOHAR,
    val textSizeSp: Float = 14f,
    val defaultQuality: String = "720p",
    val maxRetries: Int = 4,
    val retryDelaySeconds: Int = 2,
    val timeoutSeconds: Int = 30,
    val speedLimitKbps: Int = 0, // 0 = unlimited
    val collisionPolicy: CollisionPolicy = CollisionPolicy.AUTO_RENAME,
    val createPlaylistSubfolder: Boolean = true,
    val customTreeUri: String? = null,
    val customFolderDisplayName: String = "Downloads/AparatDownloader"
)

data class DownloadTaskItem(
    val id: String,
    val index: Int,
    val videoHash: String,
    val title: String,
    val durationSeconds: Int = 0,
    val preferredQuality: String,
    val selectedQuality: String = "",
    val downloadUrl: String = "",
    val destinationRelativeSubdir: String = "",
    val fileName: String = "",
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long = -1L,
    val errorMessage: String = "",
    val isPlaylistItem: Boolean = false,
    val playlistId: String? = null,
    val playlistTitle: String? = null,
    val availableQualities: List<VideoQualityOption> = emptyList()
) {
    val progressFraction: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f

    val progressPercent: Int
        get() = (progressFraction * 100f).toInt().coerceIn(0, 100)
}

data class QualityFallbackPrompt(
    val taskId: String,
    val videoTitle: String,
    val requestedQuality: String,
    val fallbackQuality: VideoQualityOption,
    val remainingCount: Int
)

data class DownloadCheckpoint(
    val videoHash: String,
    val url: String,
    val destinationPath: String,
    val partPath: String,
    val expectedBytes: Long,
    val downloadedBytes: Long,
    val eTag: String?,
    val lastModified: String?,
    val acceptRanges: Boolean,
    val updatedAtEpochMs: Long
)
