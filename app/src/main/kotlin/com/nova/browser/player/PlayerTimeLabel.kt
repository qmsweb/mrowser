package com.nova.browser.player

import java.util.Locale

/**
 * The player's own progress label: `mm:ss / mm:ss`, or `h:mm:ss` on either side once an hour is
 * reached. It is drawn by the app (media3's `exo_position`/`exo_duration` are hidden) so the
 * digits are **Western** whatever the app's locale is, and so the label can sit centred.
 */
object PlayerTimeLabel {

    /** Unknown duration, shown on the right until the timeline reports a real one. */
    private const val UNKNOWN = "--:--"
    private const val UNKNOWN_WITH_HOURS = "--:--:--"

    /**
     * [positionMs] is clamped to `0..duration` when the duration is known, so an overtaken or
     * negative value can never print a time past the bar. A negative or zero duration is unknown.
     */
    fun format(positionMs: Long, durationMs: Long): String {
        val known = durationMs > 0L
        val position = if (known) positionMs.coerceIn(0L, durationMs) else positionMs.coerceAtLeast(0L)
        val hours = (known && durationMs >= HOUR_MS) || position >= HOUR_MS
        val right = if (known) clock(durationMs, hours) else if (hours) UNKNOWN_WITH_HOURS else UNKNOWN
        return "${clock(position, hours)} / $right"
    }

    private fun clock(ms: Long, hours: Boolean): String {
        val totalSeconds = ms.coerceAtLeast(0L) / 1000L
        val h = totalSeconds / 3600L
        val m = (totalSeconds % 3600L) / 60L
        val s = totalSeconds % 60L
        return if (hours) {
            // No leading zero on the hours, two digits on minutes and seconds.
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%02d:%02d", m, s)
        }
    }

    private const val HOUR_MS = 3_600_000L
}
