package com.civiluma.aparatdownloader

import com.civiluma.aparatdownloader.engine.FileIntegrityValidator
import com.civiluma.aparatdownloader.extraction.AparatExtractor
import com.civiluma.aparatdownloader.model.CollisionPolicy
import com.civiluma.aparatdownloader.model.UrlKind
import com.civiluma.aparatdownloader.model.VideoQualityOption
import com.civiluma.aparatdownloader.parsing.AparatUrlParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CoreTests {

    @Test
    fun parseVideoAndPlaylistUrls() {
        val v1 = AparatUrlParser.parse("https://www.aparat.com/v/och5ydz?playlist=22832094")
        assertEquals(UrlKind.VIDEO, v1.kind)
        assertEquals("och5ydz", v1.videoHash)
        assertEquals("22832094", v1.playlistId)

        val v2 = AparatUrlParser.parse("http://aparat.com/v/AbCd123/")
        assertEquals(UrlKind.VIDEO, v2.kind)
        assertEquals("AbCd123", v2.videoHash)

        val embed = AparatUrlParser.parse("https://www.aparat.com/video/video/embed/videohash/xyz987/vt/frame")
        assertEquals(UrlKind.VIDEO, embed.kind)
        assertEquals("xyz987", embed.videoHash)

        val pl = AparatUrlParser.parse("https://www.aparat.com/playlist/22832094?t=1")
        assertEquals(UrlKind.PLAYLIST, pl.kind)
        assertEquals("22832094", pl.playlistId)

        val bad = AparatUrlParser.parse("https://example.com/v/12345")
        assertEquals(UrlKind.UNKNOWN, bad.kind)
    }

    @Test
    fun parseVideoJsonAndSelectQuality() {
        val sampleJson = """
            {
              "data": {
                "attributes": {
                  "title": "Sample Civil Video",
                  "duration": 185,
                  "sender_name": "CivilUMA",
                  "file_link_all": [
                    {"profile": "360p", "urls": ["https://cdn.aparat.com/v360.mp4"]},
                    {"profile": "720p", "urls": ["https://cdn.aparat.com/v720.mp4"]},
                    {"profile": "hls", "urls": ["https://cdn.aparat.com/master.m3u8"]}
                  ]
                }
              }
            }
        """.trimIndent()

        val extractor = AparatExtractor()
        val meta = extractor.parseVideoV1Json("och5ydz", sampleJson)
        assertEquals("Sample Civil Video", meta.title)
        assertEquals(185, meta.durationSeconds)
        assertEquals(3, meta.qualities.size)

        val (exact, isExact) = AparatExtractor.selectBestQuality(meta.qualities, "720p")
        assertTrue(isExact)
        assertEquals("720p", exact?.profile)

        val (fallback, isExactFallback) = AparatExtractor.selectBestQuality(meta.qualities, "1080p")
        assertFalse(isExactFallback)
        assertEquals("720p", fallback?.profile)
    }

    @Test
    fun parsePlaylistJson() {
        val playlistJson = """
            {
              "data": {
                "attributes": {
                  "title": "My Playlist"
                }
              },
              "included": [
                {"type": "Video", "attributes": {"uid": "v111", "title": "Part 1", "duration": 60}},
                {"type": "Video", "attributes": {"uid": "v222", "title": "Part 2", "duration": 120}}
              ]
            }
        """.trimIndent()

        val pl = AparatExtractor().parsePlaylistV1Json("22832094", playlistJson)
        assertEquals("My Playlist", pl.title)
        assertEquals(2, pl.items.size)
        assertEquals("v111", pl.items[0].videoHash)
        assertEquals(2, pl.items[1].index)
    }

    @Test
    fun validateIntegrityHelpers() {
        val clean = FileIntegrityValidator.sanitizeFileName("Test: Video / 01 * ?")
        assertFalse(clean.contains(":"))
        assertFalse(clean.contains("/"))

        assertTrue(FileIntegrityValidator.isValidContentRange("bytes 1024-4095/8192", 1024L))
        assertFalse(FileIntegrityValidator.isValidContentRange("bytes 0-4095/8192", 1024L))

        val tmpDir = createTempDir("aparat_test")
        try {
            val existing = File(tmpDir, "video.mp4").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            val renamed = FileIntegrityValidator.resolveCollisionFile(existing, CollisionPolicy.AUTO_RENAME)
            assertNotNull(renamed)
            assertEquals("video_(1).mp4", renamed?.name)

            val skipped = FileIntegrityValidator.resolveCollisionFile(existing, CollisionPolicy.SKIP)
            assertNull(skipped)
        } finally {
            tmpDir.deleteRecursively()
        }
    }
}
