package com.nova.browser.stream

import com.nova.browser.web.UrlHost

/** Pure classification of a network URL by media role. */
object MediaUrlClassifier {

    /**
     * [MSE] never comes from a URL: it is the hint [MediaProbe] sends when the page appends to a
     * `MediaSource` (hls.js/dash.js, or an encrypted blob player). Such a stream has no URL the
     * native player could fetch, so it is reported rather than handed off.
     */
    enum class MediaKind { MANIFEST_HLS, MANIFEST_DASH, PROGRESSIVE, SUBTITLE, SEGMENT, MSE, OTHER }

    private val AD_HOSTS = setOf(
        "doubleclick.net", "googlesyndication.com", "google-analytics.com",
        "googletagmanager.com", "googleadservices.com", "adservice.google.com",
        "imasdk.googleapis.com", "amazon-adsystem.com", "adnxs.com", "scorecardresearch.com",
        // Dailymotion's own ad delivery: its player asks for an ad manifest before the episode,
        // and that host is unreachable on some networks — taking it meant a 20-second timeout.
        "dmxleo.dailymotion.com"
    )

    /**
     * Whole-file containers. The list is about *recognition*: a file the sniffer cannot name is
     * never offered at all, so `.avi`/`.wmv`/`.rmvb` are collected even though media3 cannot
     * decode them — the player then says which format failed instead of nothing happening.
     */
    private val PROGRESSIVE_EXTENSIONS = listOf(
        ".mp4", ".m4v", ".webm", ".mkv", ".flv",
        ".avi", ".wmv", ".asf", ".mov", ".rmvb", ".rm",
        ".m2ts", ".mts", ".ogv", ".3gp", ".mpg", ".mpeg"
    )

    /** Filename words that mark a piece of a stream rather than a whole file. */
    private val SEGMENT_WORDS = setOf("init", "dashinit", "seg", "segment", "chunk", "frag", "fragment")

    /** Same words glued to a number, as in "seg12" / "chunk0001". */
    private val SEGMENT_PREFIX = Regex("^(init|seg|segment|chunk|frag|fragment)\\d+$")

    /** Path words that name a manifest endpoint when they sit beside an "hls"/"dash" segment. */
    private val HLS_ENDPOINT_WORDS = setOf("manifest", "playlist", "master", "index", "chunklist")

    /** Query values that name the format without an extension: `?format=hls`, `?type=m3u8`. */
    private val HLS_FORMAT_VALUES = setOf("hls", "m3u8", "m3u")
    private val DASH_FORMAT_VALUES = setOf("dash", "mpd")

    /** Extensionless markers, word-bounded so "format=mpd" matches but "jumped" does not. */
    private val HLS_TOKEN = Regex("(^|[^a-z0-9])m3u8([^a-z0-9]|$)")
    private val PLAYLIST_M3U_TOKEN = Regex("(^|[^a-z0-9])playlist\\.m3u([^a-z0-9]|$)")
    private val DASH_TOKEN = Regex("(^|[^a-z0-9])mpd([^a-z0-9]|$)")
    private val NON_ALNUM = Regex("[^a-z0-9]+")

    fun classify(url: String): MediaKind {
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        val query = url.substringAfter('?', "").substringBefore('#').lowercase()
        return when {
            path.endsWith(".m3u8") -> MediaKind.MANIFEST_HLS
            path.endsWith(".mpd") -> MediaKind.MANIFEST_DASH
            path.endsWith(".vtt") || path.endsWith(".srt") -> MediaKind.SUBTITLE
            path.endsWith(".ts") || path.endsWith(".m4s") -> MediaKind.SEGMENT
            PROGRESSIVE_EXTENSIONS.any { path.endsWith(it) } ->
                if (isSegmentLike(path)) MediaKind.SEGMENT else MediaKind.PROGRESSIVE
            // Extensionless endpoints (hls.js/dash.js often request /manifest?token=… or
            // /live?format=m3u8). Checked only after every extension rule above, so a real
            // segment or progressive file keeps its own classification.
            hasHlsMarker(path, query) -> MediaKind.MANIFEST_HLS
            hasDashMarker(path, query) -> MediaKind.MANIFEST_DASH
            else -> MediaKind.OTHER
        }
    }

    /** Extensionless HLS: a marker token, a format value, or an "hls" path segment beside a
     *  manifest word. */
    private fun hasHlsMarker(path: String, query: String): Boolean {
        val haystack = "$path $query"
        if (HLS_TOKEN.containsMatchIn(haystack) || PLAYLIST_M3U_TOKEN.containsMatchIn(haystack)) return true
        if (formatValueIn(query, HLS_FORMAT_VALUES)) return true
        // /hls/manifest?token=… names neither m3u8 nor mpd; the path shape is the marker.
        val words = path.split(NON_ALNUM).filter { it.isNotEmpty() }
        return "hls" in words && words.any { it in HLS_ENDPOINT_WORDS }
    }

    private fun hasDashMarker(path: String, query: String): Boolean {
        if (DASH_TOKEN.containsMatchIn("$path $query")) return true
        if (formatValueIn(query, DASH_FORMAT_VALUES)) return true
        // /dash/manifest?token=… names no mpd; the path shape is the marker, as for HLS.
        val words = path.split(NON_ALNUM).filter { it.isNotEmpty() }
        return "dash" in words && words.any { it in HLS_ENDPOINT_WORDS }
    }

    /**
     * True when a query parameter's value is exactly one of [values]: `?format=hls`,
     * `?type=mpd&…`. Only the value is read — a token that happens to contain "hls" is not a
     * format — and a parameter with no value (`?hls`) counts as itself.
     */
    private fun formatValueIn(query: String, values: Set<String>): Boolean {
        if (query.isEmpty()) return false
        for (part in query.split('&')) {
            if (part.isEmpty()) continue
            val equals = part.indexOf('=')
            val name = if (equals < 0) part else part.substring(0, equals)
            val value = if (equals < 0) name else part.substring(equals + 1)
            if (value in values) return true
        }
        return false
    }

    /**
     * .mp4 is both a whole file and the segment container of fMP4 HLS/DASH, and a request
     * carries no Content-Type to tell them apart. Judge the filename: a segment is named
     * after its role ("init.mp4", "chunk-0001.mp4") or is a bare/zero-padded number, while
     * a whole file is named after its content ("Solaris.1972.1080p.mp4").
     */
    private fun isSegmentLike(path: String): Boolean {
        val name = path.substringAfterLast('/').substringBeforeLast('.')
        if (name.isEmpty()) return false
        if (name.all { it.isDigit() }) return true
        val words = name.split(NON_ALNUM).filter { it.isNotEmpty() }
        if (words.any { it in SEGMENT_WORDS || SEGMENT_PREFIX.matches(it) }) return true
        // A zero-padded trailing number is a segment index; a plain one could be a year or a height.
        val last = words.lastOrNull() ?: return false
        return words.size > 1 && last.length > 1 && last.startsWith("0") && last.all { it.isDigit() }
    }

    fun isAdHost(url: String, denylist: Set<String> = AD_HOSTS): Boolean {
        val host = hostOf(url) ?: return false
        return denylist.any { host == it || host.endsWith(".$it") }
    }

    private fun hostOf(url: String): String? = UrlHost.of(url)
}
