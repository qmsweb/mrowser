package com.ipvio.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** #73: the memory line of the load report (pure JVM logic). */
class LoadReportMemoryTest {
    private val mb = 1048576L

    @Test
    fun showsHeapBudgetAndSizePerLanguage() {
        val line = LoadReportLogic.memoryLine(
            maxHeap = 256 * mb,
            budget = 157 * mb,
            bytes = mapOf("fr" to 120 * mb, "en" to 80 * mb),
            hidden = setOf("en"),
        )
        assertTrue(line.startsWith("memory: heap 256.0 MB, budget for the list 157.0 MB, shown languages 120.0 MB"))
        assertTrue(line.contains("fr 120.0 MB"))
        assertTrue(line.contains("en 80.0 MB"))
    }

    @Test
    fun noDataSaysSo() {
        val line = LoadReportLogic.memoryLine(512 * mb, 300 * mb, emptyMap(), emptySet())
        assertTrue(line.endsWith("per language: no data"))
    }

    @Test
    fun untaggedLanguageHasAName() {
        val line = LoadReportLogic.memoryLine(256 * mb, 100 * mb, mapOf("" to 5 * mb), emptySet())
        assertTrue(line.contains("untagged 5.0 MB"))
    }

    @Test
    fun noAddressInLine() {
        val line = LoadReportLogic.memoryLine(256 * mb, 100 * mb, mapOf("fr" to mb), emptySet())
        assertEquals(false, line.contains("http"))
    }
}
