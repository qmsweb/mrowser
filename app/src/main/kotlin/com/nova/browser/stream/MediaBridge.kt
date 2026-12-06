package com.nova.browser.stream

import android.webkit.JavascriptInterface
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Receives [MediaProbe]'s candidate URLs from the page. The call arrives on a WebView thread,
 * which is fine — [StreamSniffer] is already thread-safe.
 *
 * Two channels: [report] for media URLs (a `video` element, a fetched manifest, a URL read out of
 * the page's own JSON), and [embed] for the `iframe`/`embed` sources a page lists but never loads
 * — the app fetches those itself to reach each server's stream ([EmbedMediaScanner]).
 *
 * Only URLs read off the page are passed, never page-controlled callbacks into the app; after the
 * WebView is gone [close] makes later calls harmless.
 */
class MediaBridge(private val sniffer: StreamSniffer) {

    @Volatile private var active = true

    /** Bounded: a page can carry a dozen iframes, not a hundred. */
    private val embeds = CopyOnWriteArrayList<String>()

    @JavascriptInterface
    fun report(url: String?, mime: String?) {
        if (!active) return
        val clean = url?.trim().orEmpty()
        if (clean.isEmpty()) return
        if (!clean.startsWith("http://", ignoreCase = true) &&
            !clean.startsWith("https://", ignoreCase = true)
        ) {
            return
        }
        sniffer.onHint(clean, mime?.takeIf { it.isNotBlank() })
    }

    /** A player page the document lists (an `iframe`/`embed`/`object` source). */
    @JavascriptInterface
    fun embed(url: String?) {
        if (!active) return
        val clean = url?.trim().orEmpty()
        if (!clean.startsWith("http://", ignoreCase = true) &&
            !clean.startsWith("https://", ignoreCase = true)
        ) {
            return
        }
        if (embeds.size >= MAX_EMBEDS || clean in embeds) return
        // The sniffer shares the ad list; an ad iframe is not a source.
        if (MediaUrlClassifier.isAdHost(clean)) return
        embeds.add(clean)
    }

    /** The embed URLs seen for the current document, oldest first. */
    fun embedUrls(): List<String> = embeds.toList()

    /** A new document starts with no embeds; the previous page's iframes are not its sources. */
    fun clearEmbeds() = embeds.clear()

    /** The WebView is going away: ignore any report still in flight from its renderer. */
    fun close() {
        active = false
    }

    companion object {
        private const val MAX_EMBEDS = 12
    }
}
