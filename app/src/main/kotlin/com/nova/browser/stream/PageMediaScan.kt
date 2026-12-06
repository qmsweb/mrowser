package com.nova.browser.stream

import com.nova.browser.stream.MediaUrlClassifier.MediaKind
import java.net.URI

/**
 * Pure: pull media URLs out of a page's own text — server-rendered JSON, inline configuration,
 * `iframe`/`embed`/`object` sources — with no per-site rules.
 *
 * Pages usually know their streams long before the network shows them: a player list in a
 * `<script type="application/json">` block, `"file":"…/master.m3u8"` in an inline config, or one
 * embed per server. Reading those covers every site the same way, with the media URL shapes as
 * the only vocabulary.
 */
object PageMediaScan {

    /** URLs one page (or one embed) may contribute. */
    const val MAX_MEDIA = 12
    const val MAX_EMBEDS = 6

    /** Hard cap on the text this scans: a bundle bigger than this is not a media list. */
    const val MAX_TEXT = 1_000_000

    /**
     * A URL-shaped token that ends in a media container or manifest. Deliberately loose at the
     * front (`//`, `/`, `https?://`) and tight at the extension, so a protocol-relative CDN link
     * inside JSON is caught as well as an absolute one.
     */
    private val MEDIA_TOKEN = Regex(
        """(?:https?:)?//[^\s"'`<>(){}|\\]{2,600}?\.(?:m3u8|mpd|mp4|m4v|webm|mkv|flv|mov|avi|wmv|m2ts|ts|m4s)(?:\?[^\s"'`<>(){}|\\]*)?""" +
            """|/[^\s"'`<>(){}|\\]{2,600}?\.(?:m3u8|mpd|mp4|m4v|webm|mkv|flv|mov|avi|wmv|m2ts|ts|m4s)(?:\?[^\s"'`<>(){}|\\]*)?""",
        RegexOption.IGNORE_CASE
    )

    private val EMBED_TAG = Regex(
        """<(?:iframe|embed|object)\b[^>]*?\b(?:src|data)\s*=\s*["']([^"']{4,2048})["']""",
        RegexOption.IGNORE_CASE
    )

    /** A link to a player page, which is where an embed for another server usually lives. */
    private val EMBED_LINK = Regex(
        """<a\b[^>]*?\bhref\s*=\s*["']([^"']*(?:/embed/|/player/|/watch/)[^"']*)["']""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Media URLs found in [html], resolved against [baseUrl] and classified — manifests and whole
     * files only. Segments and subtitles are dropped: the caller wants something to play.
     */
    fun mediaUrls(html: String, baseUrl: String): List<String> {
        if (html.isEmpty() || html.length > MAX_TEXT) return emptyList()
        val text = unescape(html)
        return MEDIA_TOKEN.findAll(text)
            .mapNotNull { match -> resolve(match.value, baseUrl) }
            .filter { url -> MediaUrlClassifier.classify(url) !in NOT_PLAYABLE }
            .distinct()
            .take(MAX_MEDIA)
            .toList()
    }

    /** Player/embed URLs the page carries, ads excluded; these are fetched and read in turn. */
    fun embedUrls(html: String, baseUrl: String): List<String> {
        if (html.isEmpty() || html.length > MAX_TEXT) return emptyList()
        val found = EMBED_TAG.findAll(html).map { it.groupValues[1] } +
            EMBED_LINK.findAll(html).map { it.groupValues[1] }
        return found
            .mapNotNull { resolve(it, baseUrl) }
            .filter { !MediaUrlClassifier.isAdHost(it) }
            .filter { MediaUrlClassifier.classify(it) == MediaKind.OTHER }
            .distinct()
            .take(MAX_EMBEDS)
            .toList()
    }

    /** JSON-escaped slashes and HTML entities are how a URL really sits inside a script. */
    private fun unescape(text: String): String = text
        .replace("\\/", "/")
        .replace("\\u002F", "/", ignoreCase = true)
        .replace("&amp;", "&")

    private fun resolve(value: String, baseUrl: String): String? {
        val clean = value.trim().trim('"', '\'', ',', ';')
        if (clean.isEmpty()) return null
        return try {
            val url = URI(baseUrl).resolve(clean).toString()
            if (url.startsWith("http://", true) || url.startsWith("https://", true)) url else null
        } catch (e: Exception) {
            // A malformed URI must never take the page's extraction down with it.
            null
        }
    }

    private val NOT_PLAYABLE = setOf(MediaKind.SEGMENT, MediaKind.SUBTITLE, MediaKind.MSE)
}
