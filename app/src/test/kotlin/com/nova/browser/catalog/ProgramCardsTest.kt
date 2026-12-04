package com.nova.browser.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgramCardsTest {

    private fun slot(title: String, start: String, seconds: Int = 1440) =
        ChannelSlot(title, ChannelScheduleJson.secondsOfDay(start)!!, seconds, "https://x/$title.mp4")

    // The durations are the ones in catalog/channels/spacetoon.json.
    private val slots = listOf(
        slot("حلقة 6", "16:43:00", 1440),
        slot("حلقة 7", "17:07:00", 1444),
        slot("حلقة 8", "17:31:04", 1370),
        slot("حلقة 9", "17:53:54", 1437)
    )

    @Test fun `now, next and the ones after it`() {
        val now = ChannelScheduleJson.secondsOfDay("17:10:00")!!
        val cards = ProgramCards.build(slots, now)
        assertEquals("الآن: حلقة 7 — حتى 17:31", cards[0])
        assertEquals("التالي: حلقة 8 — 17:31 إلى 17:53", cards[1])
        assertEquals("حلقة 9 — 17:53 إلى 18:17", cards[2])
    }

    @Test fun `after the last slot, next wraps to the top of the day`() {
        val now = ChannelScheduleJson.secondsOfDay("23:00:00")!!
        val cards = ProgramCards.build(slots, now)
        assertTrue(cards[0].startsWith("الآن: حلقة 9"))
        assertTrue(cards[1].startsWith("التالي: حلقة 6"))
    }

    @Test fun `a slot that crosses midnight reports the hour modulo the day`() {
        val late = listOf(slot("ليلي", "23:50:00", seconds = 1200), slot("صباحي", "00:10:00"))
        val now = ChannelScheduleJson.secondsOfDay("23:55:00")!!
        assertEquals("الآن: ليلي — حتى 0:10", ProgramCards.build(late, now)[0])
    }

    @Test fun `before the first slot, the last one from yesterday is on air`() {
        val now = ChannelScheduleJson.secondsOfDay("00:05:00")!!
        assertTrue(ProgramCards.build(slots, now)[0].startsWith("الآن: حلقة 9"))
    }

    @Test fun `an empty schedule says nothing`() {
        assertEquals(emptyList<String>(), ProgramCards.build(emptyList(), 0))
    }

    @Test fun `cards and messages alternate`() {
        val cards = listOf("card1", "card2")
        val messages = listOf("m1", "m2", "m3")
        assertEquals(listOf("card1", "m1", "card2", "m2", "m3"), ProgramCards.interleave(cards, messages))
        assertEquals(cards, ProgramCards.interleave(cards, emptyList()))
        assertEquals(messages, ProgramCards.interleave(emptyList(), messages))
    }

    @Test fun `the clock is plain hours and padded minutes`() {
        assertEquals("16:43", ProgramCards.clock(16 * 3600 + 43 * 60))
        assertEquals("0:05", ProgramCards.clock(5 * 60))
        assertEquals("0:00", ProgramCards.clock(86_400))
    }
}
