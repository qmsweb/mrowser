package com.ipvio.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SportSlotsTest {
    private fun ch(i: Int) = Item("c$i", Kind.LIVE, "Sky Sport $i", null, "http://h/live/u/p/$i.ts", null, "DE | Sport", tvgId = "s$i")

    @Test fun showsOfLaterChannelsAreCollected() {
        // 100 sports channels with 30 shows each: before, collecting stopped after 1,200 shows (40 channels)
        val chans = (1..100).map { ch(it) }
        val now = 100_000L
        val progs: (Item) -> List<EpgEntry> = { c ->
            (0 until 30).map { k -> EpgEntry(if (c.id == "c95" && k == 3) "Bayern München - 1. FC Köln" else "Show $k", "", now + k * 3600L, now + k * 3600L + 3600) }
        }
        val all = SportLogic.collect(chans, progs, now)
        assertEquals(3000, all.size)
        assertTrue(all.any { it.ch.id == "c95" && it.prog.title.startsWith("Bayern") })
    }

    @Test fun currentDropsEndedShowsAndSetsRunning() {
        val c = ch(1)
        val now = 10_000L
        val all = SportLogic.collect(listOf(c), { listOf(EpgEntry("A", "", 9_000, 11_000), EpgEntry("B", "", 11_000, 12_000)) }, now)
        val later = SportLogic.current(all, 11_500, 48 * 3600L)
        assertEquals(listOf("B"), later.map { it.prog.title })
        assertTrue(later.single().live)
    }

    @Test fun displayStaysCapped() {
        val chans = (1..10).map { ch(it) }
        val now = 0L
        val all = SportLogic.collect(chans, { (0 until 50).map { k -> EpgEntry("S$k", "", 100L + k, 200L + k) } }, now)
        val (n, s) = SportLogic.display(SportLogic.current(all, now, 48 * 3600L), 20)
        assertEquals(0, n.size)
        assertEquals(20, s.size)
    }
}
