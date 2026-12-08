package com.nova.browser.stream

/**
 * A liiivideo page (`liiivideo.com/embed-<code>.html`) is a page, not a stream: it builds a
 * Playerjs player from a config that sits inside a Dean Edwards packed block
 * (`eval(function(p,a,c,k,e,d){…}('…',36,123,'…'.split('|')))`), and the manifest named there is
 * signed with a token that belongs to that one page load (`?t=…&s=…&e=40320…`). Such a URL can
 * never be written into a channel file — it is stale by the next round of the schedule — so the
 * channel file carries the page and this turns the page's HTML into a manifest the player can use.
 *
 * Pure string work only, like [DailymotionLink]: the fetch lives with the caller, so the rules can
 * be tested without a network or a device.
 */
object LiiiLink {

    /** The page shape: a liiivideo embed, which is what the drama sites iframe. */
    private val EMBED_PATH = Regex("""/embed-[0-9A-Za-z]+""", RegexOption.IGNORE_CASE)

    /** The packer's header: payload, base, word count, then the dictionary. */
    private val PACKED = Regex(
        """eval\(function\(p,a,c,k,e,[dr]\)\{.*?\}\('(.*?)',(\d+),(\d+),'(.*?)'\.split\('\|'\)""",
        setOf(RegexOption.DOT_MATCHES_ALL)
    )

    /**
     * What the unpacked config calls the manifest. Older blocks say `file:`; newer ones may quote
     * the key (JWPlayer's `sources:[{file:"…"}]`) or use single quotes around the URL.
     */
    private val SOURCES = listOf(
        Regex("""\bhls[0-9]*\b\s*:\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE),
        Regex("""\bfile\b["']?\s*:\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    )

    /**
     * Hosts that carry the URL as plain text rather than in a `file:` key: vidmoly, anafast and
     * mp4plus all put either the manifest or the progressive file straight into the page so an
     * ordinary player can fetch it. HLS is preferred over MP4 when both are present (a page often
     * lists an MP4 preview beside its real manifest).
     */
    private val PLAIN = listOf(
        Regex(
            """https?://[^\s"'<>\\]+?\.m3u8(?:\?[^\s"'<>\\]*)?""",
            RegexOption.IGNORE_CASE
        ),
        Regex(
            """https?://[^\s"'<>\\]+?\.mp4(?:\?[^\s"'<>\\]*)?""",
            RegexOption.IGNORE_CASE
        )
    )

    /** True when [url] is one of these player pages rather than a playable media URL. */
    fun isPlayerPage(url: String): Boolean {
        val text = url.trim()
        if (!EMBED_PATH.containsMatchIn(text)) return false
        val host = try { java.net.URI(text).host?.lowercase() } catch (e: Exception) { null } ?: return false
        return host.startsWith("liiivideo.") || host.contains(".liiivideo.")
    }

    /**
     * The manifest URL a player page names, or null when the page carries none (a removed file,
     * a "premium only" wall, or a page that is not a player at all).
     *
     * The packed block is unpacked first because the URL is cut into dictionary words there
     * (`a://1j.1i.1h/…`), so scanning the raw HTML finds nothing.
     */
    fun streamFromHtml(html: String): String? {
        // A packed block can sit beside a plain JWPlayer config (vidmoly keeps its slide list in
        // one), so the whole page is expanded instead of only the packed payload.
        val text = unpack(html).replace("\\/", "/").replace("&amp;", "&")
        for (pattern in SOURCES) {
            for (match in pattern.findAll(text)) {
                val url = match.groupValues[1].trim()
                if (url.startsWith("http://") || url.startsWith("https://")) return url
            }
        }
        for (pattern in PLAIN) {
            val url = pattern.find(text)?.value?.trim().orEmpty()
            if (url.startsWith("http://") || url.startsWith("https://")) return url
        }
        return null
    }

    /**
     * The headers this host's own player sends. The CDN answers without them today, and the page
     * is the only thing allowed to say otherwise, so they are applied when the stream came from a
     * player page rather than on every request.
     */
    fun requestHeaders(): Map<String, String> = mapOf(
        "Referer" to "https://liiivideo.com/",
        "Origin" to "https://liiivideo.com"
    )

    /** The packer's own digit alphabet, case-sensitive as it writes it: 0-9, then a-z, then A-Z. */
    private const val DIGITS = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"

    /**
     * The HTML with the packed block expanded, or the HTML unchanged when it was not packed.
     * The algorithm is the packer's own: a word token that is a number in base `a` and lands
     * inside the dictionary is replaced by the dictionary's word.
     */
    fun unpack(html: String): String {
        val match = PACKED.find(html) ?: return html
        val payload = match.groupValues[1]
        // `a` is the packer's radix and real pages use 61 and 62 as well as 36. Anything outside
        // 2..62 (or not a number at all) is not a block we can read, so the page is left untouched
        // rather than letting Kotlin's own radix check throw.
        val base = match.groupValues[2].toIntOrNull() ?: return html
        if (base !in 2..62) return html
        val words = match.groupValues[4].split('|')
        val expanded = Regex("""\b[0-9A-Za-z]+\b""").replace(payload) { token ->
            val index = decode(token.value, base, words.size)
            if (index != null && words[index].isNotEmpty()) {
                words[index]
            } else {
                token.value
            }
        }
        // Keep the rest of the page: a plain player config next to the packed block must survive
        // so [streamFromHtml] can still see it.
        return html.substring(0, match.range.first) + expanded + html.substring(match.range.last + 1)
    }

    /**
     * The dictionary index [token] names in [base], or null when it is not a word of that packer:
     * a character outside the packer's alphabet for that base, or an index past [wordCount].
     */
    private fun decode(token: String, base: Int, wordCount: Int): Int? {
        if (token.isEmpty()) return null
        var value = 0L
        for (c in token) {
            val digit = DIGITS.indexOf(c)
            if (digit < 0 || digit >= base) return null
            value = value * base + digit
            // Stops an absurdly long token from overflowing, too.
            if (value >= wordCount) return null
        }
        return value.toInt()
    }
}
