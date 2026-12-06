package com.nova.browser.data

/**
 * A stream the player left part-way through, for the "continue watching" list.
 *
 * [url] is the stream's identity (one entry per URL). [requestJson] is the serialized
 * [com.nova.browser.stream.PlaybackRequest] that opened it — headers and cookies included — so the
 * entry can be replayed exactly as it was, even after the page that produced it is gone.
 * [updatedAt] is epoch millis, used for the newest-first order and the time-ago label.
 */
data class WatchEntry(
    val url: String,
    val title: String,
    val requestJson: String,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
    /** The page's own title, for the row's name; blank on entries saved before it existed. */
    val pageName: String = "",
    /**
     * true when the video played inside the page's own `<video>` (HTML5/MSE) rather than in the
     * native player. Such an entry has no [requestJson]; replaying it opens [url] and seeks.
     */
    val page: Boolean = false
)
