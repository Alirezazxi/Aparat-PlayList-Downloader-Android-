package com.civiluma.aparatdownloader.engine

import java.io.File
import java.io.RandomAccessFile

object FileIntegrityValidator {
    fun sanitizeFileName(raw: String, maxLength: Int = 96): String {
        val cleaned = raw
            .replace(Regex("[\\\\/:*?\"<>|\\x00-\\x1F]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('.')
        val safe = if (cleaned.isBlank()) "aparat_video" else cleaned
        return if (safe.length > maxLength) safe.substring(0, maxLength).trim() else safe
    }

    fun resolveCollisionFile(targetFile: File, policy: com.civiluma.aparatdownloader.model.CollisionPolicy): File? {
        if (!targetFile.exists()) return targetFile
        return when (policy) {
            com.civiluma.aparatdownloader.model.CollisionPolicy.OVERWRITE -> targetFile
            com.civiluma.aparatdownloader.model.CollisionPolicy.SKIP -> null
            com.civiluma.aparatdownloader.model.CollisionPolicy.ASK,
            com.civiluma.aparatdownloader.model.CollisionPolicy.AUTO_RENAME -> {
                val parent = targetFile.parentFile ?: File(".")
                val name = targetFile.name
                val dotIdx = name.lastIndexOf('.')
                val base = if (dotIdx > 0) name.substring(0, dotIdx) else name
                val ext = if (dotIdx > 0) name.substring(dotIdx) else ""
                var counter = 1
                var candidate: File
                do {
                    candidate = File(parent, "${base}_($counter)$ext")
                    counter++
                } while (candidate.exists() && counter < 10_000)
                candidate
            }
        }
    }

    fun isValidContentRange(contentRangeHeader: String?, expectedOffset: Long): Boolean {
        if (contentRangeHeader.isNullOrBlank()) return false
        // Format: bytes <start>-<end>/<total|*>
        val match = Regex("^bytes\\s+(\\d+)-(\\d+)/(\\d+|\\*)$", RegexOption.IGNORE_CASE)
            .find(contentRangeHeader.trim()) ?: return false
        val start = match.groupValues[1].toLongOrNull() ?: return false
        val end = match.groupValues[2].toLongOrNull() ?: return false
        return start == expectedOffset && end >= start
    }

    fun isMp4HeaderValid(file: File): Boolean {
        if (!file.exists() || file.length() < 12L) return false
        return try {
            RandomAccessFile(file, "r").use { raf ->
                val buf = ByteArray(12)
                val read = raf.read(buf)
                if (read < 12) return false
                val boxType = String(buf, 4, 4, Charsets.US_ASCII)
                boxType == "ftyp" || boxType == "moov" || boxType == "mdat" || boxType == "free"
            }
        } catch (_: Exception) {
            false
        }
    }

    fun validateCompletedPart(partFile: File, expectedTotalBytes: Long, isHls: Boolean): Pair<Boolean, String> {
        if (!partFile.exists()) return false to "Temporary .part file missing"
        val actual = partFile.length()
        if (actual <= 0L) return false to "Downloaded file is empty"
        if (expectedTotalBytes > 0L && actual != expectedTotalBytes) {
            return false to "Size mismatch: expected $expectedTotalBytes bytes, got $actual bytes"
        }
        if (!isHls && !isMp4HeaderValid(partFile)) {
            return false to "Invalid MP4 container header"
        }
        return true to "OK"
    }
}
