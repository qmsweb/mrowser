package com.nova.browser.player

/**
 * Pure: which headers the player sends on its first attempt, and when a failure earns one more
 * try with the full set [com.nova.browser.stream.PlaybackHeaders] built.
 *
 * Measured on the real Spacetoon CDN: the same manifest is 200 with no headers, with only a
 * `User-Agent`, and with only an `Origin` — but 403 (OpenResty) with a `Referer`. Some edges gate
 * on the Referer being present at all, so it (and `Origin`) are only sent once the minimal set has
 * already failed. The full set is still the fallback because other CDNs do require them.
 */
object PlaybackAttempts {

    /**
     * Status codes that can mean "the headers are not what this edge wants", rather than "the
     * stream is gone": a Referer it refuses is reported as 403, and a misspelt request as 404.
     */
    val HEADER_REJECTED_CODES = setOf(401, 403, 404, 405)

    /**
     * The first attempt's headers: what a media request itself needs. Cookie is not here — the
     * data source resolves it per request host, so a session cookie never rides along to another.
     */
    fun minimal(full: Map<String, String>, acceptLanguage: String): Map<String, String> = buildMap {
        full.header("User-Agent")?.let { put("User-Agent", it) }
        put("Accept", full.header("Accept") ?: "*/*")
        put("Accept-Language", full.header("Accept-Language") ?: acceptLanguage)
    }

    /**
     * Whether a player failure should be retried with the full set instead of shown to the user.
     * Only the first (minimal) attempt qualifies — the full set gets exactly one try — and only
     * for an HTTP failure a header could be blamed for. A timeout, a decode error or a 500 is the
     * stream's problem, and sending a Referer would not change it.
     */
    fun shouldRetryWithFullSet(attempt: Int, httpStatusFailure: Boolean, responseCode: Int?): Boolean =
        attempt == 0 && (httpStatusFailure || (responseCode != null && responseCode in HEADER_REJECTED_CODES))

    private fun Map<String, String>.header(name: String): String? =
        entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value?.ifEmpty { null }
}
