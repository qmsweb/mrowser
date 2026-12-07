package com.nova.browser.stream

import java.net.URI
import org.json.JSONObject

/**
 * The vidara player page (`vidara.to/e/<filecode>`).
 *
 * Unlike liiivideo and its kind, the page does not name its manifest in the HTML: the player posts
 * the file code to `https://vidara.to/api/stream` and the answer carries a signed master playlist.
 * The token in that URL belongs to the caller's IP and to that one answer, so it can never be
 * written into a channel file — the channel carries the page and this turns the API's JSON into a
 * stream the native player can use.
 *
 * Pure string work only, like [LiiiLink] and [ServerPageLink]: the POST lives with the caller, so
 * these rules are unit-tested without a network or a device.
 */
object VidaraLink {

    /** The one host whose play pages speak the stream API. */
    private const val HOST = "vidara.to"

    /** The page shape the channel stores: `/e/<filecode>`. */
    private const val PAGE_PREFIX = "/e/"

    /** True when [url] is one of vidara's player pages rather than a media URL. */
    fun isPlayerPage(url: String): Boolean {
        val text = url.trim()
        if (text.isEmpty()) return false
        val uri = runCatching {
            URI(if (text.contains("://")) text else "https://$text")
        }.getOrNull() ?: return false
        if (!uri.host.equals(HOST, ignoreCase = true) &&
            !uri.host.equals("www.$HOST", ignoreCase = true)
        ) {
            return false
        }
        val path = uri.path.orEmpty()
        return path.startsWith(PAGE_PREFIX) && path.removePrefix(PAGE_PREFIX).isNotBlank()
    }

    /** The last non-empty path segment of [url] — the code the API wants — or null. */
    fun filecodeFrom(url: String): String? {
        val text = url.trim()
        if (text.isEmpty()) return null
        val uri = runCatching {
            URI(if (text.contains("://")) text else "https://$text")
        }.getOrNull() ?: return null
        return uri.path.orEmpty().split('/').lastOrNull { it.isNotBlank() }
    }

    /** The URL the page's own player posts to. */
    fun apiUrl(): String = "https://$HOST/api/stream"

    /** The body the page's own player posts, as JSON. */
    fun requestJson(filecode: String): String = JSONObject(
        mapOf(
            "filecode" to filecode,
            "device" to "web",
            "codecs" to listOf("h265", "av1")
        )
    ).toString()

    /** `streaming_url` from the API's answer, or null. */
    fun streamFromJson(body: String): String? = runCatching {
        val json = JSONObject(body)
        if (json.isNull("streaming_url")) return null
        val url = json.optString("streaming_url").trim()
        if (!url.startsWith("http://") && !url.startsWith("https://")) return null
        if (!looksLikeManifest(url)) return null
        url
    }.getOrNull()

    /** Alias used by the caller: an API answer's stream, if it carries one. */
    fun resolveJson(body: String): String? = streamFromJson(body)

    /** The headers this host's own player sends with the POST and with the stream it gets. */
    fun requestHeaders(): Map<String, String> = mapOf(
        "Referer" to "https://$HOST/",
        "Origin" to "https://$HOST"
    )

    /** A manifest, not a progressive file: `.m3u8` in the path or in the query (`.m3u8?token=…`). */
    private fun looksLikeManifest(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        return uri.path.orEmpty().lowercase().contains(".m3u8") ||
            uri.query.orEmpty().lowercase().contains(".m3u8")
    }
}
