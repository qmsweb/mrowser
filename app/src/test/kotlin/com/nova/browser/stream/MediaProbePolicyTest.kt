package com.nova.browser.stream

import com.nova.browser.stream.MediaUrlClassifier.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaProbePolicyTest {

    @Test fun `an extensionless api-style url is a suspect`() {
        assertTrue(MediaProbePolicy.isSuspect("https://cdn.net/hls/8f3c2a"))
        assertTrue(MediaProbePolicy.isSuspect("https://cdn.net/stream/abc123?token=1"))
    }

    @Test fun `a url with any extension is not probed`() {
        assertFalse(MediaProbePolicy.isSuspect("https://cdn.net/app.js"))
        assertFalse(MediaProbePolicy.isSuspect("https://cdn.net/font.woff2"))
        assertFalse(MediaProbePolicy.isSuspect("https://cdn.net/index.php"))
        // Classified already: a manifest, a file, or a piece of one.
        assertFalse(MediaProbePolicy.isSuspect("https://cdn.net/master.m3u8"))
        assertFalse(MediaProbePolicy.isSuspect("https://cdn.net/movie.mp4"))
        assertFalse(MediaProbePolicy.isSuspect("https://cdn.net/seg123"))
        assertFalse(MediaProbePolicy.isSuspect("https://cdn.net/12"))
    }

    @Test fun `ads, other schemes and non-GET requests are not probed`() {
        assertFalse(MediaProbePolicy.isSuspect("https://doubleclick.net/track/abc"))
        assertFalse(MediaProbePolicy.isSuspect("data:text/plain,hello"))
        assertFalse(MediaProbePolicy.isSuspect("https://cdn.net/api/episode", "POST"))
    }

    @Test fun `pick prefers media-shaped paths and caps the batch`() {
        val urls = listOf(
            "https://s.net/api/episode/7",
            "https://s.net/hls/abc",
            "https://s.net/api/ping",
            "https://s.net/hls/abc" // duplicate
        )
        val picked = MediaProbePolicy.pick(urls, max = 3)
        assertEquals(listOf("https://s.net/hls/abc", "https://s.net/api/episode/7", "https://s.net/api/ping"), picked)
        assertEquals(MediaProbePolicy.MAX_PROBES, MediaProbePolicy.pick((1..20).map { "https://s.net/p$it" }).size)
    }

    @Test fun `a manifest mime is decisive even with no extension`() {
        assertEquals(
            MediaKind.MANIFEST_HLS,
            MediaProbePolicy.kindOf("application/vnd.apple.mpegurl", "https://s.net/live/1", null)
        )
        assertEquals(
            MediaKind.MANIFEST_DASH,
            MediaProbePolicy.kindOf("application/dash+xml; charset=utf-8", "https://s.net/live/2", null)
        )
    }

    @Test fun `a video mime on an extensionless url is a whole file`() {
        assertEquals(
            MediaKind.PROGRESSIVE,
            MediaProbePolicy.kindOf("video/mp4", "https://s.net/media/8f3c", null)
        )
    }

    @Test fun `a segment mime is never a stream`() {
        assertNull(MediaProbePolicy.kindOf("video/mp2t", "https://s.net/live/1", null))
        assertNull(MediaProbePolicy.kindOf("video/iso.segment", "https://s.net/live/1", byteArrayOf(1, 2, 3, 4)))
    }

    @Test fun `octet-stream falls back to the first bytes`() {
        assertEquals(
            MediaKind.MANIFEST_HLS,
            MediaProbePolicy.kindOf("application/octet-stream", "https://s.net/live/1", "#EXTM3U\n#EXT-X-VERSION:3\n".toByteArray())
        )
        assertEquals(
            MediaKind.MANIFEST_DASH,
            MediaProbePolicy.kindOf("application/octet-stream", "https://s.net/live/1", "<?xml version=\"1.0\"?><MPD ...".toByteArray())
        )
        assertEquals(
            MediaKind.PROGRESSIVE,
            MediaProbePolicy.kindOf("application/octet-stream", "https://s.net/file/1", byteArrayOf(0, 0, 0, 24) + "ftypisom".toByteArray())
        )
        assertEquals(
            MediaKind.PROGRESSIVE,
            MediaProbePolicy.kindOf(null, "https://s.net/file/2", byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte(), 0x01, 0x02))
        )
        assertNull(MediaProbePolicy.kindOf("application/octet-stream", "https://s.net/live/1", "<html><body>".toByteArray()))
    }
}
