package com.nova.browser.stream

import com.nova.browser.stream.MediaUrlClassifier.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmbedMediaScannerTest {

    /** Serves canned pages by URL, records the order they were fetched in. */
    private class FakeFetch(private val pages: Map<String, FetchedPage>) : PageFetch {
        val fetched = mutableListOf<String>()
        val headerSets = mutableListOf<Map<String, String>>()

        override fun get(url: String, headers: Map<String, String>): FetchedPage? {
            fetched.add(url)
            headerSets.add(headers)
            return pages[url]
        }
    }

    private fun html(url: String, body: String) = FetchedPage(url, "text/html; charset=utf-8", body)

    @Test fun `a stream named by an embed page is found with that page as its referer`() {
        val embed = "https://player.net/embed/abc"
        val fetch = FakeFetch(mapOf(embed to html(embed, "<script src='/p.js'></script>\"https://cdn.net/hls/a/master.m3u8\"")))
        val found = EmbedMediaScanner(fetch).scan(listOf(embed)) { mapOf("Referer" to it) }
        assertEquals(1, found.size)
        assertEquals("https://cdn.net/hls/a/master.m3u8", found[0].url)
        assertEquals(MediaKind.MANIFEST_HLS, found[0].kind)
        assertEquals(embed, found[0].referer)
    }

    @Test fun `one unopened server behind another is followed once`() {
        val outer = "https://player.net/embed/outer"
        val inner = "https://player.net/embed/inner"
        val fetch = FakeFetch(
            mapOf(
                outer to html(outer, "<iframe src=\"$inner\"></iframe>"),
                inner to html(inner, "\"https://cdn.net/v/movie.mp4\"")
            )
        )
        val found = EmbedMediaScanner(fetch).scan(listOf(outer)) { emptyMap() }
        assertEquals(listOf("https://cdn.net/v/movie.mp4"), found.map { it.url })
        assertEquals(listOf(outer, inner), fetch.fetched)
        assertEquals(inner, found[0].referer)
    }

    @Test fun `an embed url that is itself a stream is taken directly`() {
        val url = "https://cdn.net/live/ch1"
        val fetch = FakeFetch(mapOf(url to FetchedPage(url, "application/vnd.apple.mpegurl", null)))
        val found = EmbedMediaScanner(fetch).scan(listOf(url)) { emptyMap() }
        assertEquals(MediaKind.MANIFEST_HLS, found.single().kind)
    }

    @Test fun `the fetch count is capped`() {
        val pages = (1..8).associate { "https://player.net/embed/$it" to html("https://player.net/embed/$it", "") }
        val fetch = FakeFetch(pages)
        EmbedMediaScanner(fetch).scan(pages.keys.toList()) { emptyMap() }
        assertEquals(EmbedMediaScanner.MAX_FETCHES, fetch.fetched.size)
    }

    @Test fun `each embed is fetched with its own headers`() {
        val a = "https://a.net/embed/1"
        val b = "https://b.net/embed/2"
        val fetch = FakeFetch(mapOf(a to html(a, ""), b to html(b, "")))
        EmbedMediaScanner(fetch).scan(listOf(a, b)) { mapOf("Referer" to it) }
        assertEquals(listOf(mapOf("Referer" to a), mapOf("Referer" to b)), fetch.headerSets)
    }

    @Test fun `a failed fetch is skipped without stopping the others`() {
        val a = "https://a.net/embed/1"
        val b = "https://b.net/embed/2"
        val fetch = FakeFetch(mapOf(b to html(b, "\"https://cdn.net/x.mpd\"")))
        val found = EmbedMediaScanner(fetch).scan(listOf(a, b)) { emptyMap() }
        assertEquals(1, found.size)
        assertTrue(fetch.fetched.contains(a))
    }
}
