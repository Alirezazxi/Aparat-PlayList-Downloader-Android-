package com.civiluma.aparatdownloader.parsing

import com.civiluma.aparatdownloader.model.ParsedAparatUrl
import com.civiluma.aparatdownloader.model.UrlKind
import java.net.URI

object AparatUrlParser {
    private val PLAYLIST_PATH_REGEX = Regex("^/?playlist/([A-Za-z0-9_-]+)")
    private val VIDEO_PATH_REGEX = Regex("^/?v/([A-Za-z0-9_-]+)")
    private val EMBED_PATH_REGEX = Regex("^/?video/video/embed/videohash/([A-Za-z0-9_-]+)")

    fun parse(rawInput: String): ParsedAparatUrl {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return ParsedAparatUrl(rawInput, UrlKind.UNKNOWN)
        }

        val normalized = when {
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("aparat.com", ignoreCase = true) ||
                trimmed.startsWith("www.aparat.com", ignoreCase = true) -> "https://$trimmed"
            else -> return ParsedAparatUrl(rawInput, UrlKind.UNKNOWN)
        }

        val uri = try {
            URI(normalized)
        } catch (_: Exception) {
            return ParsedAparatUrl(rawInput, UrlKind.UNKNOWN)
        }

        val host = uri.host?.lowercase() ?: return ParsedAparatUrl(rawInput, UrlKind.UNKNOWN)
        if (host != "aparat.com" && host != "www.aparat.com" && !host.endsWith(".aparat.com")) {
            return ParsedAparatUrl(rawInput, UrlKind.UNKNOWN)
        }

        val path = (uri.path ?: "").trim('/')
        val queryParams = parseQuery(uri.rawQuery)

        // 1. Explicit playlist URL: /playlist/{id}
        PLAYLIST_PATH_REGEX.find(path)?.let { match ->
            val pid = match.groupValues[1]
            return ParsedAparatUrl(
                originalUrl = rawInput,
                kind = UrlKind.PLAYLIST,
                playlistId = pid,
                canonicalUrl = "https://www.aparat.com/playlist/$pid"
            )
        }

        // 2. Video URL: /v/{hash} (optionally carrying ?playlist={id})
        VIDEO_PATH_REGEX.find(path)?.let { match ->
            val vHash = match.groupValues[1]
            val pid = queryParams["playlist"]?.takeIf { it.isNotBlank() }
            return ParsedAparatUrl(
                originalUrl = rawInput,
                kind = UrlKind.VIDEO,
                videoHash = vHash,
                playlistId = pid,
                canonicalUrl = "https://www.aparat.com/v/$vHash"
            )
        }

        // 3. Embed URL: /video/video/embed/videohash/{hash}/vt/frame
        EMBED_PATH_REGEX.find(path)?.let { match ->
            val vHash = match.groupValues[1]
            return ParsedAparatUrl(
                originalUrl = rawInput,
                kind = UrlKind.VIDEO,
                videoHash = vHash,
                canonicalUrl = "https://www.aparat.com/v/$vHash"
            )
        }

        return ParsedAparatUrl(rawInput, UrlKind.UNKNOWN)
    }

    private fun parseQuery(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val result = mutableMapOf<String, String>()
        for (pair in rawQuery.split('&')) {
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val key = pair.substring(0, idx)
                val value = pair.substring(idx + 1)
                result[key] = value
            }
        }
        return result
    }
}
