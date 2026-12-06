package com.nova.browser.stream

import com.nova.browser.stream.MediaUrlClassifier.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaHttpProbeTest {

    /** Records what was asked and answers from a per-method script. */
    private class FakeTransport(
        private val answers: Map<String, ProbeResponse?>
    ) : ProbeTransport {
        val calls = mutableListOf<Pair<String, String>>()

        override fun request(url: String, method: String, headers: Map<String, String>): ProbeResponse? {
            calls.add(method to url)
            return answers[method]
        }
    }

    @Test fun `head with an hls type decides without a body`() {
        val transport = FakeTransport(
            mapOf("HEAD" to ProbeResponse(200, "application/vnd.apple.mpegurl", null))
        )
        val kind = MediaHttpProbe(transport).probe("https://s.net/live/1", emptyMap())
        assertEquals(MediaKind.MANIFEST_HLS, kind)
        assertEquals(listOf("HEAD" to "https://s.net/live/1"), transport.calls)
    }

    @Test fun `a refused head falls back to a range get`() {
        val transport = FakeTransport(
            mapOf(
                "HEAD" to ProbeResponse(405, null, null),
                "GET" to ProbeResponse(206, "application/octet-stream", "#EXTM3U\n".toByteArray())
            )
        )
        val kind = MediaHttpProbe(transport).probe("https://s.net/hls/abc", emptyMap())
        assertEquals(MediaKind.MANIFEST_HLS, kind)
        assertEquals(listOf("HEAD", "GET"), transport.calls.map { it.first })
    }

    @Test fun `an extensionless mp4 is a whole file`() {
        val transport = FakeTransport(
            mapOf("HEAD" to ProbeResponse(200, "video/mp4", null))
        )
        assertEquals(MediaKind.PROGRESSIVE, MediaHttpProbe(transport).probe("https://s.net/media/8f3c", emptyMap()))
    }

    @Test fun `no answer or a plain html page gives nothing`() {
        assertNull(MediaHttpProbe(FakeTransport(mapOf())).probe("https://s.net/x", emptyMap()))
        val html = FakeTransport(
            mapOf(
                "HEAD" to ProbeResponse(200, "text/html", null),
                "GET" to ProbeResponse(200, "text/html", "<!DOCTYPE html>".toByteArray())
            )
        )
        assertNull(MediaHttpProbe(html).probe("https://s.net/page", emptyMap()))
    }

    @Test fun `the range get carries the captured headers`() {
        var seen: Map<String, String> = emptyMap()
        val probe = MediaHttpProbe { _, method, headers ->
            if (method == "GET") seen = headers
            null
        }
        probe.probe("https://s.net/live/1", mapOf("User-Agent" to "ua", "Referer" to "https://site.net/"))
        assertEquals("bytes=0-511", seen["Range"])
        assertEquals("ua", seen["User-Agent"])
        assertTrue(seen.containsKey("Referer"))
    }
}
