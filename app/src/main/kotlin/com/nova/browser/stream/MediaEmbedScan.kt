package com.nova.browser.stream

import android.util.Log
import java.net.HttpURLConnection
import java.net.URL

/** One fetched player page: where it ended up, what it claimed to be, and its text. */
data class FetchedPage(val url: String, val contentType: String?, val body: String?)

/** A stream located behind an embed page, with the page a player must use as its Referer. */
data class FoundStream(
    val url: String,
    val kind: MediaUrlClassifier.MediaKind,
    val referer: String
)

/** The network half of [EmbedMediaScanner], injectable so the scan is testable on the JVM. */
fun interface PageFetch {
    fun get(url: String, headers: Map<String, String>): FetchedPage?
}

/**
 * Reads the player pages a site lists but never opens. A page with four servers usually has four
 * `iframe`/`embed` sources, and only the one it auto-starts actually requests a stream; the other
 * three exist solely as URLs. Fetching each with the page's own headers/cookies and scanning its
 * HTML for media URLs turns them into sources the player can offer — generically, since nothing
 * here knows any site.
 *
 * Depth is one: an embed page is read for media URLs and for further embeds, but the second level
 * is not followed again, and the total number of fetches per page is capped.
 */
class EmbedMediaScanner(
    private val fetch: PageFetch = HttpPageFetch()
) {

    /**
     * Media URLs found behind [embedUrls]. [headersFor] builds the request headers per URL, since
     * each embed host needs its own Referer and Cookie — a session cookie must not cross hosts.
     */
    fun scan(
        embedUrls: List<String>,
        headersFor: (String) -> Map<String, String>
    ): List<FoundStream> {
        val out = mutableListOf<FoundStream>()
        val seen = HashSet<String>()
        val queue = ArrayDeque(embedUrls.distinct().take(MAX_FETCHES))
        var budget = MAX_FETCHES
        while (queue.isNotEmpty() && budget-- > 0) {
            val embedUrl = queue.removeFirst()
            if (!seen.add(embedUrl)) continue
            val page = fetch.get(embedUrl, headersFor(embedUrl)) ?: continue
            val referer = page.url.ifBlank { embedUrl }
            val type = page.contentType?.substringBefore(';')?.trim()?.lowercase()
            // The embed URL answered with a media type: it is not a page, it is the stream.
            val direct = type?.let { MediaMimeType.kindOf(it) }
            if (direct != null && direct in PLAYABLE) {
                out.add(FoundStream(referer, direct, referer))
                continue
            }
            val body = page.body ?: continue
            PageMediaScan.mediaUrls(body, referer).forEach { url ->
                val kind = MediaUrlClassifier.classify(url)
                if (kind in PLAYABLE) out.add(FoundStream(url, kind, referer))
            }
            // One level further: a player page that hosts the other servers' iframes. `seen` is
            // NOT updated here — it marks a page as fetched, and the loop's own check adds it; a
            // filter that consumed the name would leave the queued page to be skipped as visited.
            PageMediaScan.embedUrls(body, referer)
                .filter { it != referer && it !in seen }
                .take(MAX_FETCHES)
                .forEach { queue.addLast(it) }
        }
        return out.distinctBy { it.url }
    }

    companion object {
        const val MAX_FETCHES = 4

        private val PLAYABLE = setOf(
            MediaUrlClassifier.MediaKind.MANIFEST_HLS,
            MediaUrlClassifier.MediaKind.MANIFEST_DASH,
            MediaUrlClassifier.MediaKind.PROGRESSIVE
        )
    }
}

/**
 * `HttpURLConnection` for the embed scan: the same headers the page would have sent (Referer,
 * Origin, Cookie, User-Agent), a hard byte cap, and text only — a video response is recognised
 * from its type, never downloaded.
 */
class HttpPageFetch(
    private val connectTimeoutMs: Int = 6_000,
    private val readTimeoutMs: Int = 6_000
) : PageFetch {

    override fun get(url: String, headers: Map<String, String>): FetchedPage? = try {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = true
        connection.connectTimeout = connectTimeoutMs
        connection.readTimeout = readTimeoutMs
        connection.setRequestProperty("Accept", "text/html,application/xhtml+xml,*/*;q=0.8")
        headers.forEach { (k, v) ->
            if (!k.equals("Host", ignoreCase = true)) connection.setRequestProperty(k, v)
        }
        val status = connection.responseCode
        val type = connection.contentType?.substringBefore(';')?.trim()?.lowercase()
        val finalUrl = connection.url?.toString().orEmpty()
        val isText = type == null || type.startsWith("text/") ||
            type == "application/json" || type == "application/xhtml+xml"
        val body = if (status in 200..299 && isText) readText(connection) else null
        connection.disconnect()
        FetchedPage(finalUrl.ifEmpty { url }, type, body)
    } catch (e: Exception) {
        Log.d(TAG, "fetch of $url failed", e)
        null
    }

    private fun readText(connection: HttpURLConnection): String? = try {
        connection.inputStream.use { input ->
            val bytes = ByteArray(MAX_BYTES)
            var read = 0
            while (read < MAX_BYTES) {
                val n = input.read(bytes, read, MAX_BYTES - read)
                if (n < 0) break
                read += n
            }
            if (read == 0) null else String(bytes, 0, read, Charsets.UTF_8)
        }
    } catch (e: Exception) {
        null
    }

    companion object {
        /** A player page is small; anything larger is not a list of sources. */
        const val MAX_BYTES = 512 * 1024
        private const val TAG = "HttpPageFetch"
    }
}
