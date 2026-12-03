package com.nova.browser.home

import com.nova.browser.R
import com.nova.browser.UiText
import java.util.Locale

/**
 * Pure display helpers for a continue-watching row: how much is left and how far along it is.
 *
 * The player stores millis, but a row is read at a glance, so the two derived values are kept
 * here — testable without Android, and shared by every row instead of recomputed ad hoc.
 */
object WatchFormat {

    /** "متبقي 12:34" — the time left, rounded up so the last partial second still shows. */
    fun remaining(durationMs: Long, positionMs: Long): String =
        UiText.get(R.string.watch_remaining, clock(durationMs - positionMs))

    /** Position as a 0..1000 fraction, the row ProgressBar's max; 0 when the duration is unknown. */
    fun progressPermille(durationMs: Long, positionMs: Long): Int {
        if (durationMs <= 0L) return 0
        val scaled = positionMs.coerceAtLeast(0L) * 1000L / durationMs
        return scaled.coerceIn(0L, 1000L).toInt()
    }

    /** `H:MM:SS` past an hour, `M:SS` below it; a negative remainder clamps to zero. */
    private fun clock(remainingMs: Long): String {
        val totalSeconds = (remainingMs.coerceAtLeast(0L) + 999L) / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }
}
