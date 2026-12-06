package com.nova.browser.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoRetryTest {

    @Test
    fun `a connection reset is retried twice, then the error screen wins`() {
        assertTrue(AutoRetry.shouldRetry(PageErrorKind.CONNECTION, attempts = 0))
        assertTrue(AutoRetry.shouldRetry(PageErrorKind.CONNECTION, attempts = AutoRetry.MAX_ATTEMPTS - 1))
        assertFalse(AutoRetry.shouldRetry(PageErrorKind.CONNECTION, attempts = AutoRetry.MAX_ATTEMPTS))
    }

    @Test
    fun `everything the retry cannot fix keeps its own screen`() {
        val kinds = PageErrorKind.values().filter { it != PageErrorKind.CONNECTION }
        kinds.forEach { assertFalse("$it must not retry", AutoRetry.shouldRetry(it, attempts = 0)) }
    }

    @Test
    fun `the backoff grows`() {
        assertTrue(AutoRetry.delayMs(0) < AutoRetry.delayMs(1))
        assertEquals(AutoRetry.delayMs(1), AutoRetry.delayMs(2))
    }

    @Test
    fun `a 5xx without a body is retried, a 4xx never`() {
        assertTrue(AutoRetry.shouldRetryHttp(503, attempts = 0))
        assertTrue(AutoRetry.shouldRetryHttp(500, attempts = AutoRetry.MAX_ATTEMPTS - 1))
        assertFalse(AutoRetry.shouldRetryHttp(502, attempts = AutoRetry.MAX_ATTEMPTS))
        assertFalse(AutoRetry.shouldRetryHttp(404, attempts = 0))
        assertFalse(AutoRetry.shouldRetryHttp(403, attempts = 0))
        assertFalse(AutoRetry.shouldRetryHttp(301, attempts = 0))
    }

    @Test fun `a 5xx retry waits less than a connection one`() {
        assertTrue(AutoRetry.httpDelayMs(0) < AutoRetry.delayMs(0))
        assertTrue(AutoRetry.httpDelayMs(0) < AutoRetry.httpDelayMs(1))
        assertEquals(AutoRetry.httpDelayMs(1), AutoRetry.httpDelayMs(5))
    }

    @Test
    fun `an empty response is a connection failure, not an unknown error`() {
        assertEquals(PageErrorKind.CONNECTION, PageError.classify(-1, "net::ERR_EMPTY_RESPONSE"))
        assertEquals(
            PageErrorKind.CONNECTION,
            PageError.classify(-1, "net::ERR_INCOMPLETE_CHUNKED_ENCODING")
        )
        assertEquals(
            PageErrorKind.CONNECTION,
            PageError.classify(-1, "net::ERR_CONTENT_LENGTH_MISMATCH")
        )
    }
}
