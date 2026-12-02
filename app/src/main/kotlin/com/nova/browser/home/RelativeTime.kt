package com.nova.browser.home

import com.nova.browser.R
import com.nova.browser.UiText

/** Pure formatter for an elapsed-millis delta into a short relative-time label. */
object RelativeTime {

    private const val MINUTE = 60_000L
    private const val HOUR = 60 * MINUTE
    private const val DAY = 24 * HOUR

    fun format(deltaMillis: Long): String = when {
        deltaMillis < MINUTE -> UiText.get(R.string.relative_just_now)
        deltaMillis < HOUR -> UiText.get(R.string.relative_minutes, deltaMillis / MINUTE)
        deltaMillis < DAY -> UiText.get(R.string.relative_hours, deltaMillis / HOUR)
        else -> UiText.get(R.string.relative_days, deltaMillis / DAY)
    }
}
