package com.nova.browser.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class ChannelLiveTest {

    private fun slot(startMinute: Int, seconds: Int, url: String = "https://cdn.net/$startMinute") =
        ChannelSlot("برنامج", startMinute * 60, seconds, url)

    private val lineup = listOf(
        slot(0, 3600, "https://cdn.net/night"),
        slot(480, 7200, "https://cdn.net/morning"),
        slot(720, 1800, "https://cdn.net/noon")
    )

    @Test fun `the clock decides the clip and how far into it we are`() {
        val playing = ChannelLive.playing(lineup, minuteOfDay = 9 * 60, secondOfMinute = 30)!!
        assertEquals("https://cdn.net/morning", playing.slot.url)
        assertEquals(1, playing.index)
        // 09:00:30 is 1h 30s into the 08:00 slot
        assertEquals(3630L, playing.offsetSeconds)
    }

    @Test fun `before the day's first slot the previous evening's last one is still on air`() {
        val evening = listOf(
            slot(480, 3600, "https://cdn.net/morning"),
            slot(1200, 2700, "https://cdn.net/evening")
        )
        // 01:00 is before the 08:00 slot, so yesterday's 20:00 one is still running
        val playing = ChannelLive.playing(evening, minuteOfDay = 60, secondOfMinute = 0)!!
        assertEquals("https://cdn.net/evening", playing.slot.url)
        // 5h of the previous day into a 45-minute clip
        assertEquals(18_000L % 2700L, playing.offsetSeconds)
    }

    @Test fun `a late slot wraps its clip inside its own window`() {
        val playing = ChannelLive.playing(lineup, minuteOfDay = 23 * 60, secondOfMinute = 50)!!
        assertEquals("https://cdn.net/noon", playing.slot.url)
        // 23:00:50 is 11h 0m 50s after the 12:00 slot
        assertEquals(39_650L % 1800L, playing.offsetSeconds)
    }

    @Test fun `a clip shorter than its slot loops until the next one`() {
        val playing = ChannelLive.playing(lineup, minuteOfDay = 10 * 60, secondOfMinute = 0)!!
        assertEquals("https://cdn.net/morning", playing.slot.url)
        // 10:00 is two hours into the 08:00 slot; the clip is 7200s, so it has just restarted
        assertEquals(0L, playing.offsetSeconds)
    }

    @Test fun `no lineup, nothing on air`() {
        assertNull(ChannelLive.playing(emptyList(), 600, 0))
    }

    @Test fun `a refreshed schedule keeps the clip that is still on air`() {
        val onAir = ChannelLive.playing(lineup, minuteOfDay = 9 * 60, secondOfMinute = 30)!!
        assertTrue(ChannelLive.keepsPlaying(onAir.slot.url, onAir))

        // The same clip moved to another slot index by an edit: still no cut.
        val moved = ChannelLive.Playing(onAir.slot, index = 2, offsetSeconds = 42)
        assertTrue(ChannelLive.keepsPlaying(onAir.slot.url, moved))

        // A different clip is on air now: the player has to switch.
        val other = ChannelLive.Playing(lineup[2], index = 2, offsetSeconds = 0)
        assertFalse(ChannelLive.keepsPlaying(onAir.slot.url, other))
    }

    @Test fun `no clip on air means nothing to keep`() {
        assertFalse(ChannelLive.keepsPlaying(null, null))
        assertFalse(ChannelLive.keepsPlaying("https://cdn.net/x", null))
    }

    @Test fun `the lineup wraps around`() {
        assertEquals(1, ChannelLive.next(lineup, 0))
        assertEquals(0, ChannelLive.next(lineup, lineup.lastIndex))
        assertEquals(0, ChannelLive.next(emptyList(), 0))
    }
}
