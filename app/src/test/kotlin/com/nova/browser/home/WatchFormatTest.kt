package com.nova.browser.home

import com.nova.browser.UiTextEnglish
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class WatchFormatTest {

    @Before fun setUp() = UiTextEnglish.install()

    @Test fun `remaining under an hour is minutes and seconds`() {
        assertEquals("30:00 left", WatchFormat.remaining(45 * 60_000L, 15 * 60_000L))
    }

    @Test fun `remaining over an hour keeps the hours`() {
        assertEquals("1:00:00 left", WatchFormat.remaining(90 * 60_000L, 30 * 60_000L))
    }

    @Test fun `remaining never goes below zero`() {
        assertEquals("0:00 left", WatchFormat.remaining(60_000L, 90_000L))
    }

    @Test fun `remaining rounds a partial second up`() {
        assertEquals("0:01 left", WatchFormat.remaining(10_000L, 9_500L))
    }

    @Test fun `progress maps the position onto 0 to 1000`() {
        assertEquals(0, WatchFormat.progressPermille(100_000L, 0L))
        assertEquals(500, WatchFormat.progressPermille(100_000L, 50_000L))
        assertEquals(1000, WatchFormat.progressPermille(100_000L, 100_000L))
    }

    @Test fun `progress clamps with an unknown duration or an overrun`() {
        assertEquals(0, WatchFormat.progressPermille(0L, 50L))
        assertEquals(0, WatchFormat.progressPermille(-1L, 50L))
        assertEquals(1000, WatchFormat.progressPermille(100L, 250L))
        assertEquals(0, WatchFormat.progressPermille(100L, -5L))
    }
}
