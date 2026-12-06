package com.nova.browser.stream

import com.nova.browser.stream.MediaUrlClassifier.MediaKind

/**
 * Pure mapping of a sniffed URL (and, when a script reported it, its Content-Type) to the media
 * role the app acts on. A MIME type is the stronger signal for an extensionless endpoint, while
 * the URL decides between a whole progressive file and a segment of one.
 */
object MediaMimeType {

    private const val HLS = "application/x-mpegURL"
    private const val DASH = "application/dash+xml"

    private val HLS_MIMES = setOf(
        "application/x-mpegurl",
        "application/vnd.apple.mpegurl",
        "application/mpegurl",
        "audio/mpegurl",
        "audio/x-mpegurl"
    )

    private val PROGRESSIVE_MIMES = setOf(
        "video/mp4",
        "video/webm",
        "video/x-matroska",
        "video/quicktime",
        "video/x-flv",
        // Containers the player may not decode (AVI/WMV), recognised so the failure can be
        // reported as a format problem instead of the URL looking like nothing at all.
        "video/x-msvideo",
        "video/avi",
        "video/x-ms-wmv",
        "video/x-ms-asf",
        "video/3gpp",
        "video/ogg",
        "video/mpeg"
    )

    private val SEGMENT_MIMES = setOf("video/mp2t", "video/iso.segment")

    /**
     * Not a real Content-Type: the marker [MediaProbe] sends for a URL it read off a `<video>`
     * element's own `src`/`<source>`. Such a URL is what the page is playing, so an extensionless
     * one (`/media/8f3c…`, a CDN endpoint with the file name in the query) is a whole file rather
     * than the segment it would look like from the network alone.
     */
    const val ELEMENT_HINT = "video/x-nova-element"

    /**
     * The marker prefix [MediaProbe] sends for a page that feeds a `MediaSource`. The part after
     * the colon is the source buffer's MIME (`mse:video/mp4`), or `blob` for a `<video>` whose
     * source is a blob URL — either way the data never exists as a URL the player could fetch.
     */
    const val MSE_PREFIX = "mse:"

    /** Marker words that make an extensionless URL segment-ish (fMP4/DASH parts). */
    private val SEGMENT_MARKER =
        Regex("(?i)(^|[^a-z0-9])(init|dashinit|seg|segment|chunk|frag|fragment)\\d*([^a-z0-9]|$)")

    fun of(url: String): String? = when (MediaUrlClassifier.classify(url)) {
        MediaKind.MANIFEST_HLS -> HLS
        MediaKind.MANIFEST_DASH -> DASH
        else -> null
    }

    /**
     * The role implied by [mime], with [url] consulted only where the type alone is ambiguous.
     * A manifest MIME is decisive even for an extensionless endpoint. With a URL, a progressive
     * container is accepted only when it looks like a whole media file: the same `video/mp4` also
     * names every fMP4 segment, and those must stay segments (or be ignored) rather than become
     * the page's stream. `application/octet-stream` is the common CDN fallback, so it is read from
     * the URL — progressive there, segment on a segment-ish URL (`.ts`, `init.mp4`, `seg/12`).
     *
     * Null means "no opinion"; [StreamSniffer.onHint] then falls back to the URL classifier.
     */
    fun kindOf(mime: String?, url: String? = null): MediaKind? {
        val type = mime?.substringBefore(';')?.trim()?.lowercase() ?: return null
        val byUrl = url?.let { MediaUrlClassifier.classify(it) }
        return when {
            type.startsWith(MSE_PREFIX) -> MediaKind.MSE
            type in HLS_MIMES -> MediaKind.MANIFEST_HLS
            type == "application/dash+xml" -> MediaKind.MANIFEST_DASH
            type in SEGMENT_MIMES -> MediaKind.SEGMENT
            type == ELEMENT_HINT -> when {
                byUrl == MediaKind.MANIFEST_HLS || byUrl == MediaKind.MANIFEST_DASH -> byUrl
                byUrl == MediaKind.SEGMENT -> MediaKind.SEGMENT
                // A segment-shaped URL keeps winning: a blob-driven player reads whole fMP4 parts
                // off its buffer, and those arrive here through the page, not through the network.
                url != null && SEGMENT_MARKER.containsMatchIn(url) -> MediaKind.SEGMENT
                else -> MediaKind.PROGRESSIVE
            }
            type in PROGRESSIVE_MIMES ->
                // With no URL, the explicit video type is all there is to go on; with a URL,
                // only a whole-file shape is a progressive file (segments must stay segments).
                if (url == null || byUrl == MediaKind.PROGRESSIVE) MediaKind.PROGRESSIVE else null
            type == "application/octet-stream" -> when {
                byUrl == MediaKind.PROGRESSIVE -> MediaKind.PROGRESSIVE
                byUrl == MediaKind.SEGMENT -> MediaKind.SEGMENT
                url != null && SEGMENT_MARKER.containsMatchIn(url) -> MediaKind.SEGMENT
                else -> null
            }
            else -> null
        }
    }
}
