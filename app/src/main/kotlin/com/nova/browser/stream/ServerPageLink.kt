package com.nova.browser.stream

import java.net.URI
import org.json.JSONArray

/**
 * The q-drama *play* page (`hd.q-drama.com/play.php?vid=…`).
 *
 * That page does not carry a stream itself: it paints the first of its alternative servers as an
 * iframe and keeps the whole list in a JavaScript array (`var servers = ["<iframe src=…>", …]`).
 * A network that blocks the first host (`liiivideo.com`) therefore leaves the page blank while the
 * later servers are perfectly reachable, and a channel file cannot name a signed manifest because
 * its token is minted per page load. This object reads the page instead: the server list, and then
 * each server page's own HTML, so the channel can hand a real stream to the native player while
 * the viewer never sees the page.
 *
 * Pure string work only — the fetches live with the caller — so these rules are unit-tested
 * without a network, like [LiiiLink] and [DailymotionLink].
 */
object ServerPageLink {

    /** The only host whose play pages carry the alternative-server list. */
    private const val HOST = "hd.q-drama.com"

    /** The page shapes: `play.php` is what the channel stores; the other two redirect/embed. */
    private val PATHS = setOf("/play.php", "/watch.php", "/embed.php")

    /** `var servers = [ … ];` (the page uses `var`; accept the other declarations too). */
    private val ARRAY_START = Regex(
        """\b(?:var|let|const)\s+servers\s*=\s*\[""",
        RegexOption.IGNORE_CASE
    )

    /** A plain `<iframe …>` / `<embed …>` tag, for watch pages with no servers array. */
    private val IFRAME = Regex("""<iframe\b[^>]*>""", RegexOption.IGNORE_CASE)

    /** The `src` of an iframe, quoted or not, and with the array's JSON-escaped `\"` too. */
    private val SRC = Regex(
        """\bsrc\s*=\s*\\?(?:"([^"]*)"|'([^']*)'|([^\s>]+))""",
        RegexOption.IGNORE_CASE
    )

    /** True when [url] is one of q-drama's player pages rather than a media URL. */
    fun isServerPage(url: String): Boolean {
        val text = url.trim()
        if (text.isEmpty()) return false
        val uri = runCatching {
            URI(if (text.contains("://")) text else "https://$text")
        }.getOrNull() ?: return false
        if (!uri.host.equals(HOST, ignoreCase = true)) return false
        return (uri.path?.lowercase() ?: "") in PATHS
    }

    /**
     * The iframe URLs the page offers, in the page's own order.
     *
     * The servers array is parsed as JSON first (the page writes it that way, with `\/` escapes and
     * real `\n`s); a page whose array is not strict JSON falls back to reading its `src` attributes
     * textually. [pageUrl] resolves a relative `src`, and is also what a play page itself passes.
     * Plain `<iframe>` tags count only when the servers array is absent, so a page that lists both
     * does not offer its own furniture as a server. De-duplicated, http(s) only, never a crash.
     */
    fun embedUrlsFromHtml(html: String, pageUrl: String? = null): List<String> {
        val array = arrayLiteral(html)
        val raw = if (array != null) {
            // Each array element is an HTML fragment; the URL lives in its src attribute.
            (fromJsonArray(array) ?: listOf(array)).flatMap { srcIn(it) }
        } else {
            IFRAME.findAll(html).flatMap { srcIn(it.value).asSequence() }.toList()
        }
        return raw.mapNotNull { resolve(it, pageUrl) }.distinct()
    }

    /**
     * The stream an embed page names, reusing the extraction that already works for liiivideo,
     * vidmoly, anafast and mp4plus. Null when the page needs JavaScript to mint its URL (vidara,
     * abyssplayer, …) or is not a player at all.
     */
    fun streamFromHtml(html: String): String? = LiiiLink.streamFromHtml(html)

    /** The text between the `[` of `var servers = [` and its matching `]`, strings respected. */
    private fun arrayLiteral(html: String): String? {
        val start = ARRAY_START.find(html)?.range?.last ?: return null
        var depth = 1
        var inString = false
        var quote = '\u0000'
        var escaped = false
        for (i in start + 1 until html.length) {
            val c = html[i]
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == quote -> inString = false
                }
            } else {
                when (c) {
                    '"', '\'' -> {
                        inString = true
                        quote = c
                    }
                    '[' -> depth++
                    ']' -> {
                        depth--
                        if (depth == 0) return html.substring(start, i + 1)
                    }
                }
            }
        }
        return null
    }

    /** The array as decoded strings, or null when it is not strict JSON (a tolerant fallback). */
    private fun fromJsonArray(text: String): List<String>? = runCatching {
        val array = JSONArray(text)
        (0 until array.length()).mapNotNull { index ->
            array.optString(index).takeIf { it.isNotBlank() }
        }
    }.getOrNull()

    /** Every `src="…"` in [html], whether or not the surrounding document is valid HTML. */
    private fun srcIn(html: String): List<String> =
        SRC.findAll(html).mapNotNull { match ->
            match.groupValues.drop(1).firstOrNull { it.isNotBlank() }
        }.toList()

    /**
     * Makes one `src` absolute. Protocol-relative URLs become https (the play page is https),
     * relative ones are resolved against the page, and everything else (`javascript:`, `data:`,
     * an app scheme) is dropped — these URLs go to the network, not to a click handler.
     */
    private fun resolve(src: String, pageUrl: String?): String? {
        val cleaned = unescape(src)
        val absolute = when {
            cleaned.startsWith("//") -> "https:$cleaned"
            cleaned.startsWith("http://") || cleaned.startsWith("https://") -> cleaned
            pageUrl != null -> runCatching {
                URI(pageUrl).resolve(cleaned).toString()
            }.getOrNull()
            else -> null
        } ?: return null
        return absolute.takeIf { it.startsWith("http://") || it.startsWith("https://") }
    }

    /** The escapes a JSON/JavaScript string leaves behind when it is read as text. */
    private fun unescape(value: String): String {
        val trimmed = value.trim().removeSuffix("\\")
        return trimmed
            .replace("\\/", "/")
            .replace("\\\"", "\"")
            .replace("\\'", "'")
            .replace("&amp;", "&")
    }
}
