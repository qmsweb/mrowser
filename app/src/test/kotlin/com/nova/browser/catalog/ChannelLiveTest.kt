package com.nova.browser.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelLiveTest {

    private fun slot(startMinute: Int, seconds: Int, url: String = "https://cdn.net/$startMinute") =
        ChannelSlot("برنامج", startMinute * 60, seconds, url)

    private val lineup = listOf(
        slot(0, 3600, "https://cdn.net/night"),
        slot(480, 7200, "https://cdn.net/morning"),
        slot(720, 1800, "https://cdn.net/noon")
    )

    @Test fun `the sequence decides the clip and how far into it we are`() {
        // 12,000 s of clips from 00:00: 09:00:30 is 32,430 s in, i.e. 8,430 s into the cycle.
        val playing = ChannelLive.playing(lineup, minuteOfDay = 9 * 60, secondOfMinute = 30)!!
        assertEquals("https://cdn.net/morning", playing.slot.url)
        assertEquals(1, playing.index)
        // The morning clip began at 3,600 s on this timeline, so 7,230 - 3,600.
        assertEquals(3630L, playing.offsetSeconds)
    }

    @Test fun `a clip that ends hands over at once, never repeats`() {
        // 58 seconds of filler at 00:00, then an episode the file lists hours later.
        val spacetoon = listOf(
            ChannelSlot("بث تجريبي", 0, 58, "https://cdn.net/demo"),
            ChannelSlot("حلقة 6", 16 * 3600 + 43 * 60, 1440, "https://cdn.net/ep6")
        )
        val playing = ChannelLive.playing(spacetoon, minuteOfDay = 5, secondOfMinute = 0)!!
        assertEquals("https://cdn.net/ep6", playing.slot.url)
        assertEquals(1, playing.index)
        assertEquals(300L - 58L, playing.offsetSeconds)
    }

    @Test fun `a clip that runs past midnight wraps its end time`() {
        val late = listOf(ChannelSlot("ليلي", 23 * 3600 + 50 * 60, 1200, "https://cdn.net/late"))
        val windows = ChannelLive.windows(late)
        assertEquals(23 * 3600 + 50 * 60, windows.single().startSecond)
        assertEquals(10 * 60, windows.single().endSecond)
    }

    @Test fun `the whole sequence repeats each cycle`() {
        val playing = ChannelLive.playing(lineup, minuteOfDay = 7 * 60, secondOfMinute = 0)!!
        // 25,200 s in = exactly two cycles of 12,600 s: back at the first clip.
        assertEquals("https://cdn.net/night", playing.slot.url)
        assertEquals(0L, playing.offsetSeconds)
    }

    @Test fun `the windows follow the sequence, not the file's clock times`() {
        val windows = ChannelLive.windows(lineup)
        assertEquals(listOf(0, 3600, 10_800), windows.map { it.startSecond })
        assertEquals(listOf(3600, 10_800, 12_600), windows.map { it.endSecond })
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

    @Test fun `mid-programme the next clip and its wait are known`() {
        // 02:00:00 is 3,600 s into the morning clip, which runs 7,200 s.
        val next = ChannelLive.nextSlot(lineup, secondOfDay = 2 * 3600)!!
        assertEquals("https://cdn.net/noon", next.slot.url)
        assertEquals(2, next.index)
        assertEquals(3600L, next.startsInSeconds)
    }

    @Test fun `one second before the boundary the next starts in one second`() {
        val next = ChannelLive.nextSlot(lineup, secondOfDay = 3 * 3600 - 1)!!
        assertEquals("https://cdn.net/noon", next.slot.url)
        assertEquals(1L, next.startsInSeconds)
    }

    @Test fun `exactly on the boundary the clip just begun is on air`() {
        val onAir = ChannelLive.playing(lineup, minuteOfDay = 3 * 60, secondOfMinute = 0)!!
        assertEquals("https://cdn.net/noon", onAir.slot.url)
        val next = ChannelLive.nextSlot(lineup, secondOfDay = 3 * 3600)!!
        assertEquals("https://cdn.net/night", next.slot.url)
        assertEquals(1800L, next.startsInSeconds)
    }

    @Test fun `a one-slot channel has nothing to prepare`() {
        assertNull(ChannelLive.nextSlot(listOf(slot(0, 3600)), secondOfDay = 600))
        assertNull(ChannelLive.nextSlot(emptyList(), secondOfDay = 600))
    }
}
