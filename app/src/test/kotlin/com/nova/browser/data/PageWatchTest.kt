package com.nova.browser.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageWatchTest {

    private fun progress(
        positionMs: Long = 60_000L,
        durationMs: Long = 3_600_000L,
        playing: Boolean = true,
        title: String = "A page"
    ) = PageWatch.Progress(true, playing, positionMs, durationMs, title)

    @Test fun `parses the progress object`() {
        val p = PageWatch.parse(
            """{"has":true,"playing":true,"positionMs":61234,"durationMs":3600000,"title":"فيلم"}"""
        )
        assertEquals(progress(positionMs = 61_234L, title = "فيلم"), p)
    }

    @Test fun `a page without a video parses as null`() {
        assertNull(PageWatch.parse("""{"has":false}"""))
        assertNull(PageWatch.parse(null))
        assertNull(PageWatch.parse("not json"))
    }

    @Test fun `an evaluated string is unwrapped`() {
        val result = JSONObject.quote("""{"has":true,"playing":false,"positionMs":1000,"durationMs":2000,"title":"t"}""")
        assertEquals(
            PageWatch.Progress(true, false, 1_000L, 2_000L, "t"),
            PageWatch.parseEvaluated(result)
        )
    }

    @Test fun `only a playing video past ten seconds and before the end is resumable`() {
        assertFalse(PageWatch.isResumable(progress(positionMs = 9_999L)))
        assertTrue(PageWatch.isResumable(progress(positionMs = 10_000L)))
        assertTrue(PageWatch.isResumable(progress(positionMs = 3_569_999L)))
        assertFalse(PageWatch.isResumable(progress(positionMs = 3_570_000L)))
        assertFalse(PageWatch.isResumable(progress(playing = false)))
    }

    @Test fun `a live or unknown duration is never recorded`() {
        assertFalse(PageWatch.isResumable(progress(durationMs = 0L)))
        assertTrue(PageWatch.isLive(progress(durationMs = 0L)))
    }

    @Test fun `a video at its end is removed`() {
        assertTrue(PageWatch.isFinished(progress(positionMs = 3_570_000L)))
        assertTrue(PageWatch.shouldRemove(progress(positionMs = 3_600_000L), "https://site.net/watch"))
        assertTrue(PageWatch.shouldRemove(progress(durationMs = 0L), "https://site.net/watch"))
        assertFalse(PageWatch.shouldRemove(progress(positionMs = 60_000L), "https://site.net/watch"))
    }

    @Test fun `about blank and the home screen are never page keys`() {
        assertFalse(PageWatch.isPage("about:blank"))
        assertFalse(PageWatch.isPage(null))
        assertFalse(PageWatch.shouldRecord(progress(), "about:blank"))
        assertTrue(PageWatch.shouldRecord(progress(), "https://site.net/watch/1"))
    }

    @Test fun `the entry carries the page url and flag`() {
        val entry = PageWatch.entry("https://site.net/watch/1", progress(positionMs = 90_000L), "An episode", 7L)
        assertEquals("https://site.net/watch/1", entry.url)
        assertEquals("An episode", entry.pageName)
        assertEquals("An episode", entry.title)
        assertEquals("", entry.requestJson)
        assertEquals(90_000L, entry.positionMs)
        assertEquals(3_600_000L, entry.durationMs)
        assertEquals(7L, entry.updatedAt)
        assertTrue(entry.page)
    }

    @Test fun `a blank title falls back to the page url`() {
        val entry = PageWatch.entry("https://site.net/watch/1", progress(), "", 1L)
        assertEquals("https://site.net/watch/1", entry.title)
    }
}
