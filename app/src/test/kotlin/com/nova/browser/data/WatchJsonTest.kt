package com.nova.browser.data

import org.junit.Assert.assertEquals
import org.junit.Test

class WatchJsonTest {

    private fun entry(url: String = "https://cdn.example/live.m3u8", at: Long = 1L) = WatchEntry(
        url = url,
        title = "A channel",
        requestJson = """{"url":"$url","headers":{},"subtitles":[],"title":"A channel"}""",
        positionMs = 30_000L,
        durationMs = 3_600_000L,
        updatedAt = at
    )

    @Test fun `round trips the list`() {
        val items = listOf(entry(at = 2L), entry(url = "https://cdn.example/other.m3u8", at = 1L))
        assertEquals(items, WatchJson.fromJson(WatchJson.toJson(items)))
    }

    @Test fun `an empty or malformed file is an empty list`() {
        assertEquals(emptyList<WatchEntry>(), WatchJson.fromJson(""))
        assertEquals(emptyList<WatchEntry>(), WatchJson.fromJson("   "))
        assertEquals(emptyList<WatchEntry>(), WatchJson.fromJson("not json"))
        assertEquals(emptyList<WatchEntry>(), WatchJson.fromJson("""{"url":"not-an-array"}"""))
    }

    @Test fun `a malformed item is skipped and the rest are kept`() {
        val good = WatchJson.toJson(listOf(entry()))
        val mixed = good.removeSuffix("]") + """,{"url":"https://cdn.example/broken.m3u8","title":7}]"""
        assertEquals(listOf(entry()), WatchJson.fromJson(mixed))
    }

    @Test fun `an entry with no url is dropped`() {
        val json = """[{"url":"","title":"x","requestJson":"{}","positionMs":1,"durationMs":2,"updatedAt":3}]"""
        assertEquals(emptyList<WatchEntry>(), WatchJson.fromJson(json))
    }

    @Test fun `a page name survives the round trip`() {
        val withName = listOf(entry().copy(pageName = "شاهدون — أفلام"))
        assertEquals(withName, WatchJson.fromJson(WatchJson.toJson(withName)))
    }

    @Test fun `an entry written before page names reads as nameless`() {
        val json = """[{"url":"https://cdn.example/live.m3u8","title":"https://site.net/watch/1","requestJson":"{}","positionMs":1,"durationMs":2,"updatedAt":3}]"""
        assertEquals("", WatchJson.fromJson(json).single().pageName)
    }

    @Test fun `a page entry survives the round trip`() {
        val page = entry(url = "https://site.net/watch/1").copy(requestJson = "", page = true)
        assertEquals(listOf(page), WatchJson.fromJson(WatchJson.toJson(listOf(page))))
    }

    @Test fun `an entry written before page playback reads as a stream entry`() {
        val json = """[{"url":"https://cdn.example/live.m3u8","title":"A channel","requestJson":"{}","positionMs":1,"durationMs":2,"updatedAt":3}]"""
        assertEquals(false, WatchJson.fromJson(json).single().page)
    }
}
