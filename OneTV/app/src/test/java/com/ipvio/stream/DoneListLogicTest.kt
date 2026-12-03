package com.ipvio.stream

import org.junit.Assert.assertEquals
import org.junit.Test

class DoneListLogicTest {
    private val a = DoneListLogic.Item("vod:a", "Show S1E1", "https://x.tld/a/index.m3u8?t=1&u=2", 436781887L)
    private val b = DoneListLogic.Item("vod:b", "Movie (2001)", "https://x.tld/b.mp4", 1234L)

    @Test
    fun roundTripKeepsEveryField() {
        assertEquals(listOf(a, b), DoneListLogic.decode(DoneListLogic.encode(listOf(a, b))))
    }

    @Test
    fun titleWithTabAndNewlineSurvives() {
        val odd = DoneListLogic.Item("vod:c", "A\tB\nC", "https://x.tld/c", 1L)
        assertEquals(listOf(odd), DoneListLogic.decode(DoneListLogic.encode(listOf(odd))))
    }

    @Test
    fun brokenLinesAreSkipped() {
        assertEquals(listOf(a), DoneListLogic.decode("garbage\n" + DoneListLogic.encode(listOf(a))))
    }

    @Test
    fun addReplacesSameId() {
        val changed = a.copy(bytes = 5L)
        assertEquals(listOf(b, changed), DoneListLogic.add(listOf(a, b), changed))
    }

    @Test
    fun removeAndMissing() {
        assertEquals(listOf(b), DoneListLogic.remove(listOf(a, b), a.id))
        assertEquals(listOf(a), DoneListLogic.missingFrom(listOf(a, b), setOf(b.id)))
    }
}
