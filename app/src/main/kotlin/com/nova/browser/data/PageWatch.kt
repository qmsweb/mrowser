package com.nova.browser.data

import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

/**
 * Continue-watching for a video that lives **inside the page** (an HTML5 `<video>` or an MSE/blob
 * source), where [com.nova.browser.player.PlayerActivity] never sees the stream.
 *
 * The thresholds and the entry shape are pure so they can be unit-tested without a WebView; the
 * activity only polls [com.nova.browser.web.PageVideoJs.progress] and applies [Progress] here.
 */
object PageWatch {

    /** Earlier than this is not worth a row. */
    const val MIN_POSITION_MS = 10_000L

    /** Within this of the end counts as finished, so a completed video leaves the list. */
    const val END_MARGIN_MS = 30_000L

    /** Poll cadence while the page's video is paused or absent. */
    const val IDLE_POLL_MS = 5_000L

    /** Poll cadence while it is playing: fast enough that a resume point is current. */
    const val PLAYING_POLL_MS = 2_000L

    /** How long a replayed page may take to produce a video to seek. */
    const val SEEK_TIMEOUT_MS = 20_000L

    /** Retry cadence while the page's video is still booting. */
    const val SEEK_RETRY_MS = 500L

    /** What the page's active video says about itself. */
    data class Progress(
        val hasVideo: Boolean,
        val playing: Boolean,
        val positionMs: Long,
        val durationMs: Long,
        /** The document title, used as the row's name. */
        val title: String
    )

    /** Parses the object [com.nova.browser.web.PageVideoJs.progress] returns; null when there is no video. */
    fun parse(json: String?): Progress? {
        if (json.isNullOrBlank()) return null
        return try {
            val o = JSONObject(json)
            if (!o.optBoolean("has", false)) return null
            Progress(
                hasVideo = true,
                playing = o.optBoolean("playing", false),
                positionMs = o.optLong("positionMs", 0L).coerceAtLeast(0L),
                // 0 (or a missing/null value) means live or not known yet.
                durationMs = o.optLong("durationMs", 0L).coerceAtLeast(0L),
                title = o.optString("title", "")
            )
        } catch (e: JSONException) {
            null
        }
    }

    /**
     * [android.webkit.WebView.evaluateJavascript] wraps a script that returns a string in another
     * JSON string. This unwraps either form, so the caller can stay one line.
     */
    fun parseEvaluated(result: String?): Progress? {
        if (result.isNullOrBlank() || result == "null") return null
        val text = try {
            when (val value = JSONTokener(result).nextValue()) {
                is String -> value
                is JSONObject -> value.toString()
                else -> return null
            }
        } catch (e: Exception) {
            return null
        }
        return parse(text)
    }

    /** A real page, never about:blank, the home screen or an app-internal URL. */
    fun isPage(url: String?): Boolean =
        url != null && (url.startsWith("http://", ignoreCase = true) ||
            url.startsWith("https://", ignoreCase = true))

    /** Playing, past the opening credits, and not within [END_MARGIN_MS] of the end. */
    fun isResumable(progress: Progress): Boolean =
        progress.hasVideo && progress.playing && progress.durationMs > 0L &&
            progress.positionMs >= MIN_POSITION_MS &&
            progress.positionMs < progress.durationMs - END_MARGIN_MS

    /** At or past the end margin: finished, not resumable. */
    fun isFinished(progress: Progress): Boolean =
        progress.hasVideo && progress.durationMs > 0L &&
            progress.positionMs >= progress.durationMs - END_MARGIN_MS

    /** No finite duration (a live stream or a source that does not know yet). */
    fun isLive(progress: Progress): Boolean = progress.hasVideo && progress.durationMs <= 0L

    fun shouldRecord(progress: Progress, url: String?): Boolean = isPage(url) && isResumable(progress)

    /**
     * Live and unknown-duration videos never keep a resume row, and neither does one at its end.
     * A page with no video is left alone: the player may simply not have built it yet.
     */
    fun shouldRemove(progress: Progress, url: String?): Boolean =
        isPage(url) && (isLive(progress) || isFinished(progress))

    /** The row for a playing page video. [title] is the document/page title. */
    fun entry(url: String, progress: Progress, title: String, now: Long): WatchEntry = WatchEntry(
        url = url,
        // A page entry has no stream URL of its own; the row's host comes from this URL anyway.
        title = title.ifBlank { url },
        requestJson = "",
        positionMs = progress.positionMs,
        durationMs = progress.durationMs,
        updatedAt = now,
        pageName = title,
        page = true
    )
}
