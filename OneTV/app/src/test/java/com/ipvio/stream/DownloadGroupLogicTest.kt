package com.ipvio.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DownloadGroupLogicTest {
    @Test
    fun episodeTitleGivesSeriesName() {
        assertEquals("Show A", DownloadGroupLogic.seriesName("Show A S3E5"))
        assertEquals("Show A", DownloadGroupLogic.seriesName("Show A S10E1"))
    }

    @Test
    fun movieHasNoSeriesName() {
        assertNull(DownloadGroupLogic.seriesName("The Movie (2001)"))
    }

    @Test
    fun episodesSortBySeasonThenEpisode() {
        val titles = listOf("S2E1", "S1E10", "S1E2").map { "Show $it" }
        assertEquals(listOf("Show S1E2", "Show S1E10", "Show S2E1"), titles.sortedBy { DownloadGroupLogic.order(it) })
    }

    @Test
    fun groupsEpisodesOfOneSeriesTogetherInOrder() {
        val titles = listOf("Movie", "Show S1E1", "Other S1E1", "Show S1E2")
        val groups = DownloadGroupLogic.group(titles) { it }
        assertEquals(listOf("Movie", "Show", "Other"), groups.map { it.first })
        assertEquals(listOf("Show S1E1", "Show S1E2"), groups[1].second)
    }
}
