package com.nova.browser.crash

import org.junit.Assert.assertTrue
import org.junit.Test

class CrashReportTest {

    @Test fun `the report names the time, the thread and the exception`() {
        val error = IllegalStateException("page did not parse")
        val text = CrashReport.format("2026-12-07T09:30:00.000Z", "io-1", error)

        assertTrue(text.startsWith("Time: 2026-12-07T09:30:00.000Z\nThread: io-1\n\n"))
        assertTrue(text.contains("java.lang.IllegalStateException: page did not parse"))
    }

    @Test fun `the causes are written too`() {
        val error = IllegalStateException("outer", IllegalArgumentException("inner"))
        val text = CrashReport.format("2026-12-07T09:30:00.000Z", "main", error)

        assertTrue(text.contains("Caused by: java.lang.IllegalArgumentException: inner"))
    }

    @Test fun `a long report is capped and marked`() {
        val error = IllegalStateException("x".repeat(200_000))
        val text = CrashReport.format("2026-12-07T09:30:00.000Z", "main", error)

        assertTrue(text.toByteArray(Charsets.UTF_8).size <= CrashReport.MAX_BYTES)
        assertTrue(text.endsWith("… (truncated)\n"))
    }

    @Test fun `the cap never splits a multi-byte character`() {
        val error = IllegalStateException("é".repeat(100_000))
        val text = CrashReport.format("2026-12-07T09:30:00.000Z", "main", error, capBytes = 1_001)

        assertTrue(text.toByteArray(Charsets.UTF_8).size <= 1_001)
        assertTrue(!text.contains('\uFFFD'))
    }

    @Test fun `a report under the cap is unchanged`() {
        val error = IllegalStateException("boom")
        val text = CrashReport.format("2026-12-07T09:30:00.000Z", "main", error, capBytes = 10_000)

        assertTrue(text.startsWith("Time: 2026-12-07T09:30:00.000Z\nThread: main\n\n"))
        assertTrue(text.contains("java.lang.IllegalStateException: boom"))
        assertTrue(!text.contains("truncated"))
    }
}
