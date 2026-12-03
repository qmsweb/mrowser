package com.ipvio.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LangMergeLogicTest {
    private data class V(val id: String, val key: String, val lang: String)

    private fun merge(list: List<V>, pref: List<String>) = LangMergeLogic.merge(list, { it.key }, { it.lang }, pref)

    @Test fun sameTitleInThreeLanguagesIsShownOnceInThePreferredLanguage() {
        val list = listOf(V("1", "inception", "en"), V("2", "inception", "de"), V("3", "inception", "tr"))
        assertEquals(listOf("2"), merge(list, listOf("de")).map { it.id })
    }

    @Test fun withoutThePreferredLanguageTheFirstVersionIsShown() {
        val list = listOf(V("1", "inception", "en"), V("2", "inception", "tr"))
        assertEquals(listOf("1"), merge(list, listOf("de")).map { it.id })
    }

    @Test fun orderOfTheListIsKept() {
        val list = listOf(V("a", "x", "en"), V("b", "y", "de"), V("c", "x", "de"), V("d", "z", "en"))
        assertEquals(listOf("b", "c", "d"), merge(list, listOf("de")).map { it.id })
    }

    @Test fun severalEntriesOfTheShownLanguageStay() {
        // Two different series with the same name in one language are not merged (T-067)
        val list = listOf(V("1", "the office", "en"), V("2", "the office", "en"), V("3", "the office", "de"))
        assertEquals(listOf("1", "2"), merge(list, listOf("en")).map { it.id })
    }

    @Test fun listWithoutSeveralLanguagesIsReturnedUnchanged() {
        val list = listOf(V("1", "a", "de"), V("2", "b", "en"), V("3", "a", "de"))
        assertSame(list, merge(list, listOf("de")))
    }

    @Test fun entriesWithoutLanguageTagCountAsOneLanguage() {
        val list = listOf(V("1", "a", LangTagLogic.UNKNOWN), V("2", "a", "de"))
        assertEquals(listOf("2"), merge(list, listOf("de")).map { it.id })
        assertEquals(listOf("1"), merge(list, listOf("en")).map { it.id })
    }

    @Test fun versionsHoldOnlyTitlesInSeveralLanguagesWithOneEntryPerLanguage() {
        val list = listOf(V("1", "a", "de"), V("2", "a", "en"), V("3", "a", "de"), V("4", "b", "de"), V("5", "b", "de"))
        val v = LangMergeLogic.versions(list, { it.key }, { it.lang })
        assertEquals(setOf("a"), v.keys)
        assertEquals(listOf("1", "2"), v.getValue("a").map { it.id })
    }

    @Test fun versionsOfAnEmptyListAreEmpty() {
        assertTrue(LangMergeLogic.versions(emptyList<V>(), { it.key }, { it.lang }).isEmpty())
    }
}
