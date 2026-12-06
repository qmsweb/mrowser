package com.nova.browser.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamSnifferTest {

    private var announced = 0
    private val pending = mutableListOf<Pair<Long, () -> Unit>>()

    private fun sniffer() = StreamSniffer(
        userAgent = { "ua" },
        onStreamAvailable = { announced++ },
        onCleared = {},
        schedule = { delayMs, task -> pending.add(delayMs to task) }
    )

    private fun runPending() {
        val due = pending.toList()
        pending.clear()
        due.forEach { it.second() }
    }

    @Test fun `announces an hls manifest at once`() {
        val s = sniffer()
        s.onPageStarted("https://site.net/watch")
        s.onRequest("https://cdn.net/master.m3u8")
        assertEquals(1, announced)
    }

    @Test fun `announces a dash manifest at once`() {
        val s = sniffer()
        s.onPageStarted("https://site.net/watch")
        s.onRequest("https://cdn.net/stream.mpd")
        assertEquals(1, announced)
        assertTrue(s.hasStream())
    }

    @Test fun `holds a progressive file until its grace window elapses`() {
        val s = sniffer()
        s.onPageStarted("https://site.net/watch")
        s.onRequest("https://cdn.net/movie.mp4")
        assertEquals(0, announced)
        assertTrue(s.hasStream())
        runPending()
        assertEquals(1, announced)
    }

    @Test fun `lets a manifest inside the grace window win the handoff`() {
        val s = sniffer()
        s.onPageStarted("https://site.net/watch")
        s.onRequest("https://cdn.net/preview.mp4")
        s.onRequest("https://cdn.net/master.m3u8")
        assertEquals(1, announced)
        runPending()
        assertEquals(1, announced)
    }

    @Test fun `drops a progressive file left pending by the previous page`() {
        val s = sniffer()
        s.onPageStarted("https://site.net/watch")
        s.onRequest("https://cdn.net/movie.mp4")
        s.onPageStarted("https://site.net/other")
        runPending()
        assertEquals(0, announced)
    }

    @Test fun `ignores segments and subtitles as a reason to hand off`() {
        val s = sniffer()
        s.onPageStarted("https://site.net/watch")
        s.onRequest("https://cdn.net/init.mp4")
        s.onRequest("https://cdn.net/fa.vtt")
        runPending()
        assertEquals(0, announced)
        assertTrue(!s.hasStream())
    }

    @Test fun `a file the page offered as a download is not handed to the player`() {
        val s = sniffer()
        s.onPageStarted("https://site.net/watch")
        s.onRequest("https://cdn.net/movie.mp4")
        s.onDownload("https://cdn.net/movie.mp4")
        runPending()
        assertEquals(0, announced)
        assertFalse(s.hasStream())
    }

    @Test fun `a download leaves the page's other streams alone`() {
        val s = sniffer()
        s.onPageStarted("https://site.net/watch")
        s.onRequest("https://cdn.net/movie.mp4")
        s.onRequest("https://cdn.net/trailer.mp4")
        s.onDownload("https://cdn.net/movie.mp4")
        runPending()
        assertEquals(1, announced)
        assertTrue(s.hasStream())
    }

    @Test fun `a main-frame file that never becomes the page is not handed to the player`() {
        // A link to a file: the request is sent, then the response turns out to be a download
        // (or arrives after the grace window, or redirects to a URL onDownload never matches).
        val s = sniffer()
        s.onPageStarted("https://site.net/watch")
        s.onRequest("https://host.net/get/movie.mp4", isForMainFrame = true)
        runPending()
        assertEquals(0, announced)
        assertFalse(s.hasStream())
    }

    @Test fun `an attachment behind a redirect does not open the player`() {
        val s = sniffer()
        s.onPageStarted("https://site.net/watch")
        s.onRequest("https://host.net/get/movie.mp4", isForMainFrame = true)
        s.onDownload("https://cdn.net/signed/movie.mp4?sig=abc")
        runPending()
        assertEquals(0, announced)
        assertFalse(s.hasStream())
    }

    @Test fun `a main-frame file the WebView opens as its page is handed to the player`() {
        val s = sniffer()
        s.onPageStarted("https://site.net/watch")
        s.onRequest("https://cdn.net/movie.mp4", isForMainFrame = true)
        s.onPageStarted("https://cdn.net/movie.mp4")
        assertTrue(s.hasStream())
        runPending()
        assertEquals(1, announced)
    }

    @Test fun `a main-frame file is dropped when a different page commits`() {
        val s = sniffer()
        s.onPageStarted("https://site.net/watch")
        s.onRequest("https://cdn.net/movie.mp4", isForMainFrame = true)
        s.onPageStarted("https://site.net/other")
        runPending()
        assertEquals(0, announced)
        assertFalse(s.hasStream())
    }

    @Test fun `a sub-resource file keeps the grace window`() {
        val s = sniffer()
        s.onPageStarted("https://site.net/watch")
        s.onRequest("https://cdn.net/movie.mp4", isForMainFrame = false)
        assertEquals(0, announced)
        runPending()
        assertEquals(1, announced)
    }

    @Test fun `a main-frame manifest still announces at once`() {
        val s = sniffer()
        s.onPageStarted("https://site.net/watch")
        s.onRequest("https://cdn.net/master.m3u8", isForMainFrame = true)
        assertEquals(1, announced)
    }

    @Test fun `a bridge hint with an hls mime announces an extensionless stream`() {
        val s = sniffer()
        s.onPageStarted("https://site.net/watch")
        s.onHint("https://cdn.net/live", "application/x-mpegURL")
        assertEquals(1, announced)
        assertTrue(s.hasStream())
    }

    @Test fun `a bridge hint for a progressive file keeps the grace window`() {
        val s = sniffer()
        s.onPageStarted("https://site.net/watch")
        s.onHint("https://cdn.net/movie.mp4", "video/mp4")
        assertEquals(0, announced)
        assertTrue(s.hasStream())
        runPending()
        assertEquals(1, announced)
    }

    @Test fun `releaseAnnouncement lets a failed stream be announced again after the cooldown`() {
        val s = sniffer()
        s.onPageStarted("https://site.net/watch")
        s.onRequest("https://cdn.net/master.m3u8")
        assertEquals(1, announced)
        s.releaseAnnouncement(StreamKey.of("https://cdn.net/master.m3u8"))
        // The cooldown is real time, so wait it out rather than fake the clock.
        Thread.sleep(StreamSniffer.ANNOUNCE_COOLDOWN_MS + 100)
        s.onRequest("https://cdn.net/master.m3u8?token=2")
        assertEquals(2, announced)
    }

    @Test fun `an mse hint marks the page and is never handed off`() {
        val s = sniffer()
        s.onPageStarted("https://site.net/watch")
        s.onHint("https://site.net/watch", "mse:video/mp4")
        assertTrue(s.usesMse())
        assertFalse(s.hasStream())
        assertEquals(0, announced)
    }

    @Test fun `the mse mark does not survive into the next page`() {
        val s = sniffer()
        s.onPageStarted("https://site.net/watch")
        s.onHint("https://site.net/watch", "mse:blob")
        s.onPageStarted("https://site.net/other")
        assertFalse(s.usesMse())
    }

    @Test fun `an extensionless get becomes a probe suspect`() {
        val s = sniffer()
        s.onPageStarted("https://site.net/watch")
        s.onRequest("https://cdn.net/hls/8f3c", headers = mapOf("Referer" to "https://site.net/"))
        assertEquals(listOf("https://cdn.net/hls/8f3c"), s.suspectUrls())
        assertFalse(s.hasStream())
    }

    @Test fun `assets and non-get requests are never probe suspects`() {
        val s = sniffer()
        s.onPageStarted("https://site.net/watch")
        s.onRequest("https://cdn.net/app.js")
        s.onRequest("https://cdn.net/font.woff2")
        s.onRequest("https://cdn.net/api/episode", method = "POST")
        assertTrue(s.suspectUrls().isEmpty())
    }

    @Test fun `suspects do not survive into the next page`() {
        val s = sniffer()
        s.onPageStarted("https://site.net/watch")
        s.onRequest("https://cdn.net/hls/8f3c")
        s.onPageStarted("https://site.net/other")
        assertTrue(s.suspectUrls().isEmpty())
    }

    @Test fun `a successful probe announces like a sniffed manifest`() {
        val s = sniffer()
        s.onPageStarted("https://site.net/watch")
        s.onRequest("https://cdn.net/hls/8f3c")
        s.onProbed("https://cdn.net/hls/8f3c", MediaUrlClassifier.MediaKind.MANIFEST_HLS)
        assertEquals(1, announced)
        assertTrue(s.hasStream())
    }

    @Test fun `a probe that finds a segment is ignored`() {
        val s = sniffer()
        s.onPageStarted("https://site.net/watch")
        s.onRequest("https://cdn.net/hls/8f3c")
        s.onProbed("https://cdn.net/hls/8f3c", MediaUrlClassifier.MediaKind.SEGMENT)
        assertEquals(0, announced)
        assertFalse(s.hasStream())
    }
}
