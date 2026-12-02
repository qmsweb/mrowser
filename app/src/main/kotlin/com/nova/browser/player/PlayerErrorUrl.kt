package com.nova.browser.player

/**
 * Pure: the compact form of the URL a failed stream was requested from — scheme, host and path,
 * with the query string and fragment dropped. A URL longer than [MAX_LENGTH] keeps its start and
 * ends in an ellipsis, so the dialog cannot be stretched by a signed CDN URL.
 */
object PlayerErrorUrl {

    const val MAX_LENGTH = 90

    fun compact(url: String, maxLength: Int = MAX_LENGTH): String {
        require(maxLength >= 1)
        val end = url.indexOfAny(charArrayOf('?', '#'))
        val withoutSuffix = if (end >= 0) url.substring(0, end) else url
        val separator = withoutSuffix.indexOf("://")
        val cleaned = if (separator <= 0) {
            withoutSuffix
        } else {
            val scheme = withoutSuffix.substring(0, separator)
            val rest = withoutSuffix.substring(separator + 3)
            val slash = rest.indexOf('/')
            val authority = (if (slash >= 0) rest.substring(0, slash) else rest)
                .substringAfterLast('@')
            val path = if (slash >= 0) rest.substring(slash) else ""
            if (authority.isEmpty()) withoutSuffix else "$scheme://$authority$path"
        }
        if (cleaned.length <= maxLength) return cleaned
        return cleaned.take(maxLength - 1) + "…"
    }
}
