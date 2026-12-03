package com.nova.browser.stream

import java.net.URI
import java.net.URISyntaxException

/**
 * Identity of a playable stream across the several requests one playback session makes: a master
 * playlist, its media playlist, and re-issued/signed variants all name the same channel once
 * ephemeral query parameters (tokens, signatures, cache busters) are dropped.
 *
 * The query is not discarded wholesale: two live channels can share one path and differ only by
 * a meaningful parameter (`?channel=mbc3` vs `?channel=spacetoon`), and dropping it would make a
 * channel switch look like the same stream. Parameters that do not change *which* stream is
 * played are removed; the rest are kept in sorted order so a reordered query still matches.
 */
object StreamKey {

    /** Parameter names that carry a time-limited grant or were added purely to bust a cache. */
    private val EPHEMERAL = Regex(
        "(?i)^(token|access_token|auth|sig|signature|expires|exp|policy|key|hdnts|st|ts|_|cache|v|t)$"
    )

    /** Identity of a playable stream: scheme+host+path plus the meaningful query, lowercased host. */
    fun of(url: String): String {
        fun fallback(): String {
            val noFragment = url.substringBefore('#')
            return noFragment.substringBefore('?') +
                meaningfulQuery(noFragment.substringAfter('?', ""))
        }
        val uri = try {
            URI(url)
        } catch (e: URISyntaxException) {
            return fallback()
        }
        val scheme = uri.scheme?.lowercase() ?: return fallback()
        val host = uri.host?.lowercase() ?: return fallback()
        val port = if (uri.port >= 0) ":${uri.port}" else ""
        return "$scheme://$host$port${uri.rawPath.orEmpty()}${meaningfulQuery(uri.rawQuery)}"
    }

    /** The `?name=value` remainder with ephemeral names removed, pairs sorted; "" when none left. */
    private fun meaningfulQuery(rawQuery: String?): String {
        if (rawQuery.isNullOrEmpty()) return ""
        val kept = rawQuery.split('&')
            .filter { it.isNotEmpty() && !isEphemeral(it.substringBefore('=')) }
            .sorted()
        return if (kept.isEmpty()) "" else "?" + kept.joinToString("&")
    }

    private fun isEphemeral(name: String): Boolean =
        EPHEMERAL.matches(name) || name.startsWith("utm_", ignoreCase = true)
}
