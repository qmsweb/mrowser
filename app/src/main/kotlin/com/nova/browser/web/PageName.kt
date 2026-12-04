package com.nova.browser.web

import java.net.URLDecoder

/**
 * Pure: the human name of a page, for lists that used to show its address.
 *
 * The player only ever knows the page's URL, so "continue watching" rows read
 * `https://site.net/watch/solaris-1972` — an address, not a name. This turns what is known into
 * the best available name:
 *
 * 1. the title the page itself reported (`WebChromeClient.onReceivedTitle`), when it is a real
 *    title and not a URL copied into it;
 * 2. else the URL's last path segment, with dashes/underscores opened up and a web-page
 *    extension dropped (`solaris-1972` → `solaris 1972`), unless the segment is generic
 *    (`index`, `watch`, …) or has no letters (`12345`);
 * 3. else the host, without a leading `www.`;
 * 4. else whatever text there was.
 */
object PageName {

    /** Extensions that say "this is a file name", never part of the page's name. */
    private val EXTENSIONS = setOf("html", "htm", "php", "asp", "aspx", "jsp", "shtml", "cgi")

    /** Path segments that name no page in particular. */
    private val GENERIC = setOf("index", "default", "home", "watch", "video", "page", "view", "main")

    /** True when [text] is an address rather than a name (some pages report their URL as title). */
    fun isAddress(text: String): Boolean {
        val t = text.trim().lowercase()
        return t.startsWith("http://") || t.startsWith("https://") || t.startsWith("www.") ||
            (t.contains("://") && !t.contains(' '))
    }

    fun display(title: String?, pageUrl: String): String {
        val t = title?.trim().orEmpty()
        if (t.isNotEmpty() && !isAddress(t)) return t
        return pathName(pageUrl) ?: hostName(pageUrl) ?: t.ifEmpty { pageUrl }
    }

    private fun hostName(url: String): String? =
        UrlHost.of(url)?.removePrefix("www.")?.ifEmpty { null }

    private fun pathName(url: String): String? {
        val afterHost = url.substringAfter("://", "")
            .substringBefore('#')
            .substringBefore('?')
        val path = if (afterHost.contains('/')) afterHost.substringAfter('/') else ""
        val raw = path.trimEnd('/').substringAfterLast('/')
        if (raw.isEmpty()) return null
        val decoded = runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
        val ext = decoded.substringAfterLast('.', "").lowercase()
        val base = if (ext in EXTENSIONS) decoded.substringBeforeLast('.') else decoded
        val readable = base.replace(Regex("[-_+]+"), " ").replace(Regex("\\s+"), " ").trim()
        if (readable.isEmpty()) return null
        if (!readable.any { it.isLetter() }) return null
        if (readable.lowercase() in GENERIC) return null
        return readable
    }
}
