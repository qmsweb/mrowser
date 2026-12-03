package com.nova.browser.stream

import android.webkit.JavascriptInterface

/**
 * Receives [MediaProbe]'s candidate URLs from the page. The call arrives on a WebView thread,
 * which is fine — [StreamSniffer] is already thread-safe.
 *
 * Only URLs read off the page are passed, never page-controlled callbacks into the app; after the
 * WebView is gone [close] makes later calls harmless.
 */
class MediaBridge(private val sniffer: StreamSniffer) {

    @Volatile private var active = true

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

    /** The WebView is going away: ignore any report still in flight from its renderer. */
    fun close() {
        active = false
    }
}
