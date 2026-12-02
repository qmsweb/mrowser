package com.nova.browser.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackAttemptsTest {

    private val full = mapOf(
        "User-Agent" to "Mozilla/5.0 (X11; Linux x86_64)",
        "Accept" to "*/*",
        "Referer" to "https://carateen.tv/",
        "Origin" to "https://carateen.tv"
    )

    // --- the first (minimal) set ---

    @Test fun `minimal drops referer and origin`() {
        val minimal = PlaybackAttempts.minimal(full, "en-US")
        assertFalse(minimal.keys.any { it.equals("Referer", ignoreCase = true) })
        assertFalse(minimal.keys.any { it.equals("Origin", ignoreCase = true) })
    }

    @Test fun `minimal keeps user agent and accept`() {
        val minimal = PlaybackAttempts.minimal(full, "en-US")
        assertEquals("Mozilla/5.0 (X11; Linux x86_64)", minimal["User-Agent"])
        assertEquals("*/*", minimal["Accept"])
    }

    @Test fun `minimal adds the requested accept language`() {
        assertEquals("en-US", PlaybackAttempts.minimal(full, "en-US")["Accept-Language"])
    }

    @Test fun `minimal prefers a language the full set already carries`() {
        val withLanguage = full + ("accept-language" to "ar-SA")
        assertEquals("ar-SA", PlaybackAttempts.minimal(withLanguage, "en-US")["Accept-Language"])
    }

    @Test fun `minimal defaults accept when the full set has none`() {
        val minimal = PlaybackAttempts.minimal(mapOf("User-Agent" to "ua"), "en-US")
        assertEquals("*/*", minimal["Accept"])
    }

    @Test fun `minimal finds a differently cased user agent`() {
        val minimal = PlaybackAttempts.minimal(mapOf("user-agent" to "ua"), "en-US")
        assertEquals("ua", minimal["User-Agent"])
    }

    @Test fun `minimal sends nothing the full set added for the page`() {
        val fullWithExtras = full + mapOf("Cookie" to "a=b", "X-Signature" to "deadbeef")
        val minimal = PlaybackAttempts.minimal(fullWithExtras, "en-US")
        assertEquals(setOf("User-Agent", "Accept", "Accept-Language"), minimal.keys)
    }

    // --- when a failure earns the full set ---

    @Test fun `first attempt retries on a bad http status`() {
        assertTrue(PlaybackAttempts.shouldRetryWithFullSet(0, httpStatusFailure = true, responseCode = 500))
    }

    @Test fun `first attempt retries on the header rejecting codes`() {
        for (code in listOf(401, 403, 404, 405)) {
            assertTrue("HTTP $code should retry", PlaybackAttempts.shouldRetryWithFullSet(0, false, code))
        }
    }

    @Test fun `first attempt does not retry on other failures`() {
        assertFalse(PlaybackAttempts.shouldRetryWithFullSet(0, false, null))
        assertFalse(PlaybackAttempts.shouldRetryWithFullSet(0, false, 400))
        assertFalse(PlaybackAttempts.shouldRetryWithFullSet(0, false, 429))
        assertFalse(PlaybackAttempts.shouldRetryWithFullSet(0, false, 503))
    }

    @Test fun `the full set is tried only once`() {
        assertFalse(PlaybackAttempts.shouldRetryWithFullSet(1, httpStatusFailure = true, responseCode = 403))
        assertFalse(PlaybackAttempts.shouldRetryWithFullSet(2, httpStatusFailure = true, responseCode = 403))
    }
}
