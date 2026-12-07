package com.nova.browser.crash

import java.io.PrintWriter
import java.io.StringWriter

/**
 * The text written to `filesDir/last-crash.txt`: when it happened, which thread died, and the
 * throwable's full stack trace (its causes included, as `printStackTrace` writes them).
 *
 * Pure, so the report's shape and its size cap can be unit-tested; the file I/O and the
 * uncaught-exception handler live in `NovaApp`.
 */
object CrashReport {

    const val FILE_NAME = "last-crash.txt"

    /** Keeps the file small enough to read into a dialog and copy from a TV remote. */
    const val MAX_BYTES = 64 * 1024

    fun format(
        timestamp: String,
        threadName: String,
        error: Throwable,
        capBytes: Int = MAX_BYTES
    ): String {
        val stack = StringWriter().also { writer ->
            PrintWriter(writer).use { error.printStackTrace(it) }
        }.toString()
        return cap("Time: $timestamp\nThread: $threadName\n\n$stack", capBytes)
    }

    /** Truncates to [capBytes] UTF-8 bytes without splitting a multi-byte character. */
    private fun cap(text: String, capBytes: Int): String {
        val bytes = text.toByteArray(Charsets.UTF_8)
        if (bytes.size <= capBytes) return text
        val marker = "\n… (truncated)\n"
        val budget = (capBytes - marker.toByteArray(Charsets.UTF_8).size).coerceAtLeast(0)
        var end = budget
        // 0x80..0xBF is a continuation byte; step back to the start of the character.
        while (end > 0 && (bytes[end].toInt() and 0xC0) == 0x80) end--
        return String(bytes, 0, end, Charsets.UTF_8) + marker
    }
}
