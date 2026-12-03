package com.nova.browser.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class StreamKeyTest {

    @Test fun `drops ephemeral query parameters and fragment`() {
        assertEquals(
            "https://cdn.net/live/ch1/master.m3u8",
            StreamKey.of("https://cdn.net/live/ch1/master.m3u8?token=abc&exp=1#t=10")
        )
    }

    @Test fun `lowercases the host but keeps the path`() {
        assertEquals(
            "https://cdn.example.net/Live/Master.m3u8",
            StreamKey.of("https://CDN.Example.NET/Live/Master.m3u8")
        )
    }

    @Test fun `two channels on the same host have different keys`() {
        assertNotEquals(
            StreamKey.of("https://cdn.net/live/mbc3/master.m3u8?token=a"),
            StreamKey.of("https://cdn.net/live/spacetoon/master.m3u8?token=b")
        )
    }

    @Test fun `a re-issued token or fragment does not change the key`() {
        assertEquals(
            StreamKey.of("https://cdn.net/live/ch1/index.m3u8?token=first"),
            StreamKey.of("https://cdn.net/live/ch1/index.m3u8?token=second#start")
        )
    }

    @Test fun `channels that differ by a query parameter have different keys`() {
        assertNotEquals(
            StreamKey.of("https://cdn.net/live/master.m3u8?channel=mbc3"),
            StreamKey.of("https://cdn.net/live/master.m3u8?channel=spacetoon")
        )
    }

    @Test fun `an added token or expiry does not change a channel's key`() {
        assertEquals(
            StreamKey.of("https://cdn.net/live/master.m3u8?channel=mbc3"),
            StreamKey.of("https://cdn.net/live/master.m3u8?channel=mbc3&token=abc&expires=1700000000")
        )
    }

    @Test fun `meaningful parameters are kept in a stable order`() {
        assertEquals(
            StreamKey.of("https://cdn.net/live/master.m3u8?channel=mbc3&lang=ar"),
            StreamKey.of("https://cdn.net/live/master.m3u8?lang=ar&channel=mbc3")
        )
    }

    @Test fun `utm parameters are dropped`() {
        assertEquals(
            "https://cdn.net/live/master.m3u8?channel=mbc3",
            StreamKey.of("https://cdn.net/live/master.m3u8?channel=mbc3&utm_source=tv&utm_medium=app")
        )
    }
}
