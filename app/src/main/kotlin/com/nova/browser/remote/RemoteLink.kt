package com.nova.browser.remote

import com.nova.browser.stream.MediaUrlClassifier
import java.net.URI
import java.net.URISyntaxException

/**
 * Turns what a phone sends into a URL the browser can act on, and decides whether it is a
 * stream (native player) or a page (WebView, where the sniffer can find streams on its own).
 *
 * Pure: the phone page is remote input, so every rule here is deterministic and testable.
 */
object RemoteLink {

    enum class Target { PLAYER, PAGE }

    private const val MAX_LENGTH = 2048

    private val ABSOLUTE = Regex("^[A-Za-z][A-Za-z0-9+.-]*://")

    /** A named URI scheme without "//", as in "mailto:…". */
    private val NAMED = Regex("^([A-Za-z][A-Za-z0-9+.-]*):(.*)$")

    /** A host:port remainder ("8080", "8080/path"), so "example.com:8080" stays a host. */
    private val HOST_PORT = Regex("^\\d+(?:[/?#].*)?$")

    /** Schemes that must never be turned into "http://<scheme>". */
    private val NON_WEB_SCHEMES = setOf(
        "http", "https", "mailto", "javascript", "data", "ftp", "ftps", "file",
        "tel", "sms", "smsto", "intent", "market", "about", "blob", "content"
    )

    fun clean(raw: String?): String? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (text.length > MAX_LENGTH) return null
        // Whitespace inside a URL is never valid, and it is what would let a phone smuggle
        // extra request syntax into the pairing page's form.
        if (text.any { it.isWhitespace() }) return null
        val absolute = if (ABSOLUTE.containsMatchIn(text)) {
            text
        } else {
            val named = NAMED.matchEntire(text)
            if (named != null) {
                val scheme = named.groupValues[1].lowercase()
                if (scheme in NON_WEB_SCHEMES || !HOST_PORT.matches(named.groupValues[2])) return null
            }
            "http://$text"
        }
        val uri = try {
            URI(absolute)
        } catch (e: URISyntaxException) {
            return null
        }
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        if (uri.host.isNullOrBlank()) return null
        return uri.toString()
    }

    fun target(url: String): Target = when (MediaUrlClassifier.classify(url)) {
        MediaUrlClassifier.MediaKind.MANIFEST_HLS,
        MediaUrlClassifier.MediaKind.MANIFEST_DASH,
        MediaUrlClassifier.MediaKind.PROGRESSIVE -> Target.PLAYER
        else -> Target.PAGE
    }
}
