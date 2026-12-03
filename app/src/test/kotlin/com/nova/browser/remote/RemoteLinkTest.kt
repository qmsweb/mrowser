package com.nova.browser.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemoteLinkTest {

    @Test fun `clean adds http to a bare host`() {
        assertEquals("http://example.com", RemoteLink.clean("example.com"))
    }

    @Test fun `clean keeps an explicit https url`() {
        assertEquals("https://a.b/c?d=1", RemoteLink.clean("https://a.b/c?d=1"))
    }

    @Test fun `clean rejects blank and malformed input`() {
        assertNull(RemoteLink.clean(null))
        assertNull(RemoteLink.clean("   "))
        assertNull(RemoteLink.clean("javascript:alert(1)"))
        assertNull(RemoteLink.clean("ftp://x"))
        assertNull(RemoteLink.clean("exa mple.com"))
        assertNull(RemoteLink.clean("a".repeat(2049)))
    }

    @Test fun `target sends media to the player and pages to the webview`() {
        assertEquals(RemoteLink.Target.PLAYER, RemoteLink.target("https://x.net/live/index.m3u8"))
        assertEquals(RemoteLink.Target.PLAYER, RemoteLink.target("https://x.net/a.mpd"))
        assertEquals(RemoteLink.Target.PLAYER, RemoteLink.target("https://x.net/v/movie.mp4?token=1"))
        assertEquals(RemoteLink.Target.PAGE, RemoteLink.target("https://x.net/watch/123"))
    }
}
