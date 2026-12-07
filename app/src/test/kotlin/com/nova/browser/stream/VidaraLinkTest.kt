package com.nova.browser.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VidaraLinkTest {

    @Test fun `vidara player pages are told apart from other urls`() {
        assertTrue(VidaraLink.isPlayerPage("https://vidara.to/e/vYvkrMygwzIEM"))
        assertTrue(VidaraLink.isPlayerPage("https://www.vidara.to/e/vYvkrMygwzIEM"))
        assertTrue(VidaraLink.isPlayerPage("  https://vidara.to/e/vYvkrMygwzIEM  "))
        assertFalse(VidaraLink.isPlayerPage("https://vidara.to/"))
        assertFalse(VidaraLink.isPlayerPage("https://vidara.to/e/"))
        assertFalse(VidaraLink.isPlayerPage("https://liiivideo.com/embed-mx9hutwvqmjh.html"))
        assertFalse(VidaraLink.isPlayerPage("https://s8-1.s1q2105.com/hls/1/master.m3u8?token=x"))
        assertFalse(VidaraLink.isPlayerPage(""))
    }

    @Test fun `the file code is the last non-empty path segment`() {
        assertEquals("vYvkrMygwzIEM", VidaraLink.filecodeFrom("https://vidara.to/e/vYvkrMygwzIEM"))
        assertEquals("vYvkrMygwzIEM", VidaraLink.filecodeFrom("https://vidara.to/e/vYvkrMygwzIEM/"))
        assertEquals("vYvkrMygwzIEM", VidaraLink.filecodeFrom("https://vidara.to/e/vYvkrMygwzIEM?x=1"))
        assertNull(VidaraLink.filecodeFrom(""))
    }

    @Test fun `the api answer yields its signed manifest`() {
        val body = """
            {"streaming_url":"https://s8-3.s1q2105.com/hls/abc123/master.m3u8?token=xyz",
             "subtitles":[]}
        """.trimIndent()
        assertEquals(
            "https://s8-3.s1q2105.com/hls/abc123/master.m3u8?token=xyz",
            VidaraLink.streamFromJson(body)
        )
    }

    @Test fun `an answer without the key or with a non-http value yields null`() {
        assertNull(VidaraLink.streamFromJson("""{"subtitles":[]}"""))
        assertNull(VidaraLink.streamFromJson("""{"streaming_url":null}"""))
        assertNull(VidaraLink.streamFromJson("""{"streaming_url":"ftp://example.com/master.m3u8"}"""))
        assertNull(VidaraLink.streamFromJson("""{"streaming_url":42}"""))
    }

    @Test fun `a value that is not a manifest yields null`() {
        assertNull(VidaraLink.streamFromJson("""{"streaming_url":"https://example.com/movie.mp4"}"""))
        assertNull(VidaraLink.streamFromJson("""{"streaming_url":"https://example.com/hls/"}"""))
    }

    @Test fun `malformed json yields null rather than crashing`() {
        assertNull(VidaraLink.streamFromJson(""))
        assertNull(VidaraLink.streamFromJson("<html>blocked</html>"))
        assertNull(VidaraLink.streamFromJson("{not json"))
    }

    @Test fun `the stream headers name the vidara site`() {
        assertEquals(
            mapOf("Referer" to "https://vidara.to/", "Origin" to "https://vidara.to"),
            VidaraLink.requestHeaders()
        )
    }

    @Test fun `the request body carries the file code`() {
        val body = VidaraLink.requestJson("vYvkrMygwzIEM")
        assertTrue(body, body.contains("\"filecode\":\"vYvkrMygwzIEM\""))
        assertTrue(body, body.contains("\"device\":\"web\""))
    }
}
