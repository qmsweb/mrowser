package com.nova.browser.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageMediaScanTest {

    @Test fun `finds a json-escaped manifest in a script`() {
        val html = """
            <script type="application/json" data-player-sources>
            [{"name":"Mega","file":"https:\/\/cdn.example.net\/hls\/8f3c\/master.m3u8?token=abc"}]
            </script>
        """.trimIndent()
        assertEquals(
            listOf("https://cdn.example.net/hls/8f3c/master.m3u8?token=abc"),
            PageMediaScan.mediaUrls(html, "https://site.net/watch/5")
        )
    }

    @Test fun `resolves a relative path against the page`() {
        val html = "<div data-src=\"/videos/film.mp4\"></div>"
        assertEquals(
            listOf("https://site.net/videos/film.mp4"),
            PageMediaScan.mediaUrls(html, "https://site.net/watch/5")
        )
    }

    @Test fun `handles a protocol-relative url and html entities`() {
        val html = "<p>//cdn.net/live/index.m3u8?x=1&amp;y=2</p>"
        val found = PageMediaScan.mediaUrls(html, "https://site.net/")
        assertEquals(listOf("https://cdn.net/live/index.m3u8?x=1&y=2"), found)
    }

    @Test fun `ignores segments, subtitles and ordinary text`() {
        val html = """
            <script>var a = "https://cdn.net/hls/seg/init.mp4";
            var b = "https://cdn.net/hls/seg/00012.m4s";
            var c = "https://cdn.net/subs/fa.vtt";
            var d = "https://site.net/about";</script>
        """.trimIndent()
        assertTrue(PageMediaScan.mediaUrls(html, "https://site.net/").isEmpty())
    }

    @Test fun `caps what one page may contribute`() {
        val html = (1..40).joinToString("\n") { "\"https://cdn.net/v/film-$it.mp4\"" }
        assertEquals(PageMediaScan.MAX_MEDIA, PageMediaScan.mediaUrls(html, "https://site.net/").size)
    }

    @Test fun `reads embed sources from iframes, objects and player links`() {
        val html = """
            <iframe src="https://player.example.net/embed/abc"></iframe>
            <object data="/player/index.html?id=7"></object>
            <a href="/embed/second-server">Server 2</a>
            <iframe src="https://ads.doubleclick.net/x"></iframe>
        """.trimIndent()
        val embeds = PageMediaScan.embedUrls(html, "https://site.net/watch/5")
        assertTrue(embeds.contains("https://player.example.net/embed/abc"))
        assertTrue(embeds.contains("https://site.net/player/index.html?id=7"))
        assertTrue(embeds.contains("https://site.net/embed/second-server"))
        assertFalse(embeds.any { it.contains("doubleclick") })
    }

    @Test fun `a media url is not mistaken for an embed page`() {
        assertTrue(PageMediaScan.embedUrls("<iframe src=\"/v/master.m3u8\"></iframe>", "https://s.net/").isEmpty())
    }
}
