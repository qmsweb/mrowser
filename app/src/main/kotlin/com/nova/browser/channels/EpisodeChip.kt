package com.nova.browser.channels

/**
 * The on-air episode chip's one rule: only a channel that asks for it shows it, and only when the
 * slot on air actually has a name. Null means "hide it".
 */
object EpisodeChip {

    fun text(enabled: Boolean, title: String?): String? {
        if (!enabled) return null
        return title?.trim()?.takeIf { it.isNotEmpty() }
    }
}
