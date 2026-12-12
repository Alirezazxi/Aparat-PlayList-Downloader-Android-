package com.civiluma.aparatdownloader.extraction

import com.civiluma.aparatdownloader.model.PlaylistItemSummary
import com.civiluma.aparatdownloader.model.PlaylistMetadata
import com.civiluma.aparatdownloader.model.VideoMetadata
import com.civiluma.aparatdownloader.model.VideoQualityOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

class AparatExtractor(
    private val timeoutMs: Int = 25_000
) {
    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"

        fun parseResolutionHeight(profile: String): Int {
            val digits = Regex("(\\d{3,4})").find(profile)?.groupValues?.get(1)?.toIntOrNull()
            return digits ?: 0
        }

        fun selectBestQuality(
            qualities: List<VideoQualityOption>,
            preferredProfile: String
        ): Pair<VideoQualityOption?, Boolean> {
            if (qualities.isEmpty()) return null to false
            val exact = qualities.firstOrNull {
                it.profile.equals(preferredProfile, ignoreCase = true)
            }
            if (exact != null) return exact to true

            val targetH = parseResolutionHeight(preferredProfile)
            val sorted = qualities.sortedWith(
                compareBy<VideoQualityOption> { it.isHls }
                    .thenByDescending { it.resolutionHeight }
            )
            // Pick closest available resolution <= targetH first, else highest available
            val lowerOrEqual = sorted
                .filter { !it.isHls && it.resolutionHeight in 1..targetH }
                .maxByOrNull { it.resolutionHeight }
            if (lowerOrEqual != null) return lowerOrEqual to false

            val nonHlsBest = sorted.firstOrNull { !it.isHls }
            return (nonHlsBest ?: sorted.first()) to false
        }
    }

    suspend fun fetchVideoMetadata(videoHash: String, probeSizes: Boolean = true): VideoMetadata =
        withContext(Dispatchers.IO) {
            val v1Url =
                "https://www.aparat.com/api/fa/v1/video/video/show/videohash/$videoHash?pr=1&mf=1&referer=external"
            val v1Body = httpGetText(v1Url)
            var meta = parseVideoV1Json(videoHash, v1Body)

            if (meta.qualities.isEmpty()) {
                val legacyUrl = "https://www.aparat.com/etc/api/video/videohash/$videoHash"
                val legacyBody = runCatching { httpGetText(legacyUrl) }.getOrNull()
                if (!legacyBody.isNullOrBlank()) {
                    meta = parseVideoLegacyJson(videoHash, legacyBody, meta)
                }
            }

            if (probeSizes && meta.qualities.isNotEmpty()) {
                val probed = coroutineScope {
                    meta.qualities.map { q ->
                        async(Dispatchers.IO) {
                            if (q.isHls || q.estimatedBytes != null) q
                            else q.copy(estimatedBytes = probeContentLength(q.url))
                        }
                    }.awaitAll()
                }
                meta = meta.copy(qualities = probed)
            }
            meta
        }

    suspend fun fetchPlaylistMetadata(playlistId: String): PlaylistMetadata =
        withContext(Dispatchers.IO) {
            val url =
                "https://www.aparat.com/api/fa/v1/video/playlist/one/playlist_id/$playlistId"
            val body = httpGetText(url)
            parsePlaylistV1Json(playlistId, body)
        }

    fun parseVideoV1Json(videoHash: String, jsonText: String): VideoMetadata {
        val root = JSONObject(jsonText)
        val data = root.optJSONObject("data") ?: JSONObject()
        val attrs = data.optJSONObject("attributes") ?: JSONObject()

        val title = attrs.optString("title").ifBlank { "Aparat_$videoHash" }
        val author = attrs.optString("sender_name")
            .ifBlank { attrs.optString("username") }
        val duration = attrs.optInt("duration", 0)
        val thumb = attrs.optString("big_poster")
            .ifBlank { attrs.optString("small_poster") }

        val qualities = mutableListOf<VideoQualityOption>()
        val fileLinkAll = attrs.optJSONArray("file_link_all")
        if (fileLinkAll != null) {
            for (i in 0 until fileLinkAll.length()) {
                val item = fileLinkAll.optJSONObject(i) ?: continue
                val profile = item.optString("profile").trim()
                val urlsArr = item.optJSONArray("urls") ?: continue
                val urlList = extractStringList(urlsArr)
                val primaryUrl = urlList.firstOrNull() ?: continue
                val isHls = profile.equals("hls", ignoreCase = true) ||
                    primaryUrl.contains(".m3u8", ignoreCase = true)
                val format = if (isHls) "m3u8" else "mp4"
                qualities.add(
                    VideoQualityOption(
                        profile = profile.ifBlank { if (isHls) "HLS" else "auto" },
                        resolutionHeight = parseResolutionHeight(profile),
                        format = format,
                        url = primaryUrl,
                        backupUrls = urlList.drop(1),
                        isHls = isHls
                    )
                )
            }
        }

        if (qualities.isEmpty()) {
            val singleLink = attrs.optString("file_link")
            if (singleLink.isNotBlank()) {
                val isHls = singleLink.contains(".m3u8", ignoreCase = true)
                qualities.add(
                    VideoQualityOption(
                        profile = if (isHls) "HLS" else "default",
                        resolutionHeight = 0,
                        format = if (isHls) "m3u8" else "mp4",
                        url = singleLink,
                        isHls = isHls
                    )
                )
            }
        }

        val sortedQualities = qualities.sortedWith(
            compareBy<VideoQualityOption> { it.isHls }
                .thenByDescending { it.resolutionHeight }
        )

        return VideoMetadata(
            videoHash = videoHash,
            title = title,
            author = author,
            durationSeconds = duration,
            thumbnailUrl = thumb,
            qualities = sortedQualities
        )
    }

    private fun parseVideoLegacyJson(
        videoHash: String,
        jsonText: String,
        fallbackMeta: VideoMetadata
    ): VideoMetadata {
        val root = JSONObject(jsonText)
        val videoObj = root.optJSONObject("video") ?: return fallbackMeta
        val title = videoObj.optString("title").ifBlank { fallbackMeta.title }
        val duration = videoObj.optInt("duration", fallbackMeta.durationSeconds)
        val thumb = videoObj.optString("big_poster").ifBlank { fallbackMeta.thumbnailUrl }
        val fileLink = videoObj.optString("file_link")
        val qualities = if (fileLink.isNotBlank()) {
            val isHls = fileLink.contains(".m3u8", ignoreCase = true)
            listOf(
                VideoQualityOption(
                    profile = if (isHls) "HLS" else "default",
                    resolutionHeight = 0,
                    format = if (isHls) "m3u8" else "mp4",
                    url = fileLink,
                    isHls = isHls
                )
            )
        } else {
            fallbackMeta.qualities
        }
        return VideoMetadata(
            videoHash = videoHash,
            title = title,
            author = fallbackMeta.author,
            durationSeconds = duration,
            thumbnailUrl = thumb,
            qualities = qualities
        )
    }

    fun parsePlaylistV1Json(playlistId: String, jsonText: String): PlaylistMetadata {
        val root = JSONObject(jsonText)
        val data = root.optJSONObject("data") ?: JSONObject()
        val attrs = data.optJSONObject("attributes") ?: JSONObject()
        val playlistTitle = attrs.optString("title").ifBlank { "Playlist_$playlistId" }

        val items = mutableListOf<PlaylistItemSummary>()
        val included = root.optJSONArray("included")
        if (included != null) {
            var orderIndex = 1
            for (i in 0 until included.length()) {
                val entry = included.optJSONObject(i) ?: continue
                val type = entry.optString("type")
                if (!type.equals("Video", ignoreCase = true)) continue
                val vAttrs = entry.optJSONObject("attributes") ?: continue
                val uid = vAttrs.optString("uid")
                    .ifBlank { entry.optString("id") }
                    .trim()
                if (uid.isBlank()) continue
                val title = vAttrs.optString("title").ifBlank { "Video_$uid" }
                val duration = vAttrs.optInt("duration", 0)
                val thumb = vAttrs.optString("big_poster")
                    .ifBlank { vAttrs.optString("small_poster") }
                items.add(
                    PlaylistItemSummary(
                        index = orderIndex++,
                        videoHash = uid,
                        title = title,
                        durationSeconds = duration,
                        thumbnailUrl = thumb
                    )
                )
            }
        }

        return PlaylistMetadata(
            playlistId = playlistId,
            title = playlistTitle,
            items = items
        )
    }

    private fun extractStringList(arr: JSONArray): List<String> {
        val out = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val s = arr.optString(i).trim()
            if (s.startsWith("http://") || s.startsWith("https://")) {
                out.add(s)
            }
        }
        return out
    }

    private fun httpGetText(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json, text/plain, */*")
            setRequestProperty("Referer", "https://www.aparat.com/")
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.use {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText()
            } ?: ""
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code while fetching $urlString")
            }
            return body
        } finally {
            conn.disconnect()
        }
    }

    private fun probeContentLength(urlString: String): Long? {
        return try {
            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Referer", "https://www.aparat.com/")
            }
            try {
                val len = conn.contentLengthLong
                if (len > 0L) len else null
            } finally {
                conn.disconnect()
            }
        } catch (_: Exception) {
            null
        }
    }
}
