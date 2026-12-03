package com.ipvio.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class EpgCacheLogicTest {
    private val h = 3_600_000L
    private fun ch(id: String, name: String, tvg: String? = null) = EpgMatchLogic.Channel(id, name, tvg, null)

    private fun sample(): EpgCacheLogic.Data = EpgCacheLogic.Data(
        urlsKey = 11L, channelSig = 22L, savedAt = 1_000L,
        progs = mapOf(
            "das.erste" to listOf(EpgEntry("News", "Daily news", 100L, 200L), EpgEntry("Film", "", 200L, 300L)),
            "zdf" to listOf(EpgEntry("News", "Other desc ü€", 150L, 250L))
        ),
        redirect = mapOf("ard" to "das.erste"), byItem = mapOf("item1" to "zdf"), truncated = false
    )

    private fun bytes(d: EpgCacheLogic.Data): ByteArray = ByteArrayOutputStream().also { EpgCacheLogic.write(it, d) }.toByteArray()

    @Test fun writeThenRead_returnsTheSameGuide() {
        val d = EpgCacheLogic.read(ByteArrayInputStream(bytes(sample())))
        assertNotNull(d); d!!
        assertEquals(11L, d.urlsKey); assertEquals(22L, d.channelSig); assertEquals(1_000L, d.savedAt)
        assertEquals(sample().progs, d.progs)
        assertEquals(mapOf("ard" to "das.erste"), d.redirect)
        assertEquals(mapOf("item1" to "zdf"), d.byItem)
        assertFalse(d.truncated)
    }

    @Test fun read_sharesEqualTitles() {
        val d = EpgCacheLogic.read(ByteArrayInputStream(bytes(sample())))!!
        assertTrue(d.progs["das.erste"]!![0].title === d.progs["zdf"]!![0].title)
    }

    @Test fun header_isReadWithoutTheShows() {
        assertEquals(Triple(11L, 22L, 1_000L), EpgCacheLogic.readHeader(ByteArrayInputStream(bytes(sample()))))
    }

    @Test fun damagedOrForeignFile_isRejected() {
        assertNull(EpgCacheLogic.read(ByteArrayInputStream(byteArrayOf(1, 2, 3))))
        assertNull(EpgCacheLogic.readHeader(ByteArrayInputStream(ByteArray(0))))
        val cut = bytes(sample()).let { it.copyOf(it.size - 5) }
        assertNull(EpgCacheLogic.read(ByteArrayInputStream(cut)))
    }

    @Test fun stop_endsTheReadAndMarksItTruncated() {
        val many = (0 until 3).associate { c -> "ch$c" to (0 until 2_500).map { EpgEntry("T$it", "", it.toLong(), it + 1L) } }
        val d = EpgCacheLogic.Data(1L, 2L, 3L, many, emptyMap(), emptyMap(), false)
        val r = EpgCacheLogic.read(ByteArrayInputStream(bytes(d))) { true }!!
        assertTrue(r.truncated)
        assertEquals(1, r.progs.size)
    }

    @Test fun decide_freshCopyForSameAddressesAndChannels_needsNoDownload() {
        val now = 100 * h
        assertEquals(EpgCacheLogic.Use.ONLY_CACHE, EpgCacheLogic.decide(Triple(1L, 2L, now - 2 * h), 1L, 2L, now, false))
    }

    @Test fun decide_oldCopyOrOtherChannels_showsCopyThenDownloads() {
        val now = 100 * h
        assertEquals(EpgCacheLogic.Use.CACHE_THEN_NETWORK, EpgCacheLogic.decide(Triple(1L, 2L, now - 12 * h), 1L, 2L, now, false))
        assertEquals(EpgCacheLogic.Use.CACHE_THEN_NETWORK, EpgCacheLogic.decide(Triple(1L, 9L, now - h), 1L, 2L, now, false))
        // clock moved back: treated as old
        assertEquals(EpgCacheLogic.Use.CACHE_THEN_NETWORK, EpgCacheLogic.decide(Triple(1L, 2L, now + h), 1L, 2L, now, false))
    }

    @Test fun decide_noCopyOtherAddressesOrReloadByHand_downloads() {
        val now = 100 * h
        assertEquals(EpgCacheLogic.Use.NETWORK, EpgCacheLogic.decide(null, 1L, 2L, now, false))
        assertEquals(EpgCacheLogic.Use.NETWORK, EpgCacheLogic.decide(Triple(7L, 2L, now), 1L, 2L, now, false))
        assertEquals(EpgCacheLogic.Use.NETWORK, EpgCacheLogic.decide(Triple(1L, 2L, now), 1L, 2L, now, true))
    }

    @Test fun urlsKey_ignoresOrderAndDuplicates() {
        assertEquals(EpgCacheLogic.urlsKey(listOf("http://a", "http://b")), EpgCacheLogic.urlsKey(listOf("http://b", "http://a", "http://a")))
        assertTrue(EpgCacheLogic.urlsKey(listOf("http://a")) != EpgCacheLogic.urlsKey(listOf("http://b")))
    }

    @Test fun channelSig_followsTheChannelSetNotItsOrder() {
        val a = listOf(ch("1", "ARD", "ard"), ch("2", "ZDF"))
        assertEquals(EpgCacheLogic.channelSig(a), EpgCacheLogic.channelSig(a.reversed()))
        assertTrue(EpgCacheLogic.channelSig(a) != EpgCacheLogic.channelSig(a + ch("3", "RTL")))
        assertTrue(EpgCacheLogic.channelSig(a) != EpgCacheLogic.channelSig(listOf(ch("1", "ARD", "ard.de"), ch("2", "ZDF"))))
    }
}
