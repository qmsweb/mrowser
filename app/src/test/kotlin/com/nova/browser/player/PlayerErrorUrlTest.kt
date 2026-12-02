package com.nova.browser.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerErrorUrlTest {

    @Test fun `keeps scheme host and path and drops the query`() {
        assertEquals(
            "https://cdn.example.com/live/index.m3u8",
            PlayerErrorUrl.compact("https://cdn.example.com/live/index.m3u8?token=abc&expires=1")
        )
    }

    @Test fun `drops a fragment too`() {
        assertEquals(
            "https://example.com/a/b",
            PlayerErrorUrl.compact("https://example.com/a/b#t=10")
        )
    }

    @Test fun `keeps the root slash and a port`() {
        assertEquals("http://example.com:8080/", PlayerErrorUrl.compact("http://example.com:8080/?x=1"))
    }

    @Test fun `strips user info`() {
        assertEquals("https://example.com/a", PlayerErrorUrl.compact("https://user:pw@example.com/a?q=1"))
    }

    @Test fun `caps a long url at the limit with an ellipsis`() {
        val url = "https://example.com/" + "a".repeat(200) + "?q=1"
        val compact = PlayerErrorUrl.compact(url)
        assertEquals(PlayerErrorUrl.MAX_LENGTH, compact.length)
        assertTrue(compact.endsWith("…"))
        assertTrue(!compact.contains('?'))
    }

    @Test fun `returns a non-url string as it is`() {
        assertEquals("about:blank", PlayerErrorUrl.compact("about:blank"))
    }
}
