package com.nova.browser.stream

import com.nova.browser.stream.MediaUrlClassifier.MediaKind

/**
 * Pure rules behind [MediaHttpProbe]: which extensionless URLs are worth asking the CDN about,
 * and what the answer means.
 *
 * A modern CDN serves a manifest from `/hls/8f3c…?token=…` — no extension, no Content-Type in
 * the request — so the network sniffer and the page probe both see nothing. The probe catches
 * those, but it costs a request per URL, so only a handful per page is ever tried and anything
 * that is obviously an asset, an ad, or a segment is skipped.
 */
object MediaProbePolicy {

    /** How many suspects a page may accumulate before further ones are ignored. */
    const val MAX_SUSPECTS = 24

    /** How many suspects one page is actually probed for. */
    const val MAX_PROBES = 6

    /**
     * Extensions that are never a media stream. A URL that ends in one of these is not probed even
     * when the classifier had no opinion: `app.js` and `font.woff2` are the page's own assets.
     */
    private val NON_MEDIA_EXTENSIONS = setOf(
        "js", "mjs", "css", "json", "map", "html", "htm", "xml", "txt", "webmanifest",
        "png", "jpg", "jpeg", "gif", "webp", "avif", "svg", "ico", "bmp",
        "woff", "woff2", "ttf", "otf", "eot",
        "wasm", "pdf", "zip", "gz", "apk", "webp"
    )

    /** A bare number or a segment role name (`seg12`, `chunk0004`) is a piece, not a stream. */
    private val SEGMENT_NAME =
        Regex("^(init|dashinit|seg|segment|chunk|frag|fragment)?\\d+$", RegexOption.IGNORE_CASE)

    /** Path words that suggest a media endpoint, used only to rank suspects against [MAX_PROBES]. */
    private val MEDIA_WORDS = listOf(
        "stream", "hls", "dash", "live", "vod", "video", "media", "manifest", "playlist",
        "play", "source", "m3u8", "mpd", "mp4", "master", "index"
    )

    /**
     * True when [url] is an extensionless GET that [MediaUrlClassifier] could not classify, on a
     * host that is not a known ad host, and is not shaped like a segment.
     */
    fun isSuspect(url: String, method: String? = "GET"): Boolean {
        if (method != null && !method.equals("GET", ignoreCase = true)) return false
        if (!url.startsWith("http://", ignoreCase = true) &&
            !url.startsWith("https://", ignoreCase = true)
        ) {
            return false
        }
        if (MediaUrlClassifier.isAdHost(url)) return false
        // Anything the classifier already recognised is not a suspect: it is either a stream
        // (handed off) or a segment/subtitle (never handed off).
        if (MediaUrlClassifier.classify(url) != MediaKind.OTHER) return false

        val path = url.substringBefore('?').substringBefore('#')
        val name = path.substringAfterLast('/')
        // Only a path with no extension at all. A dynamic page (`index.php`, `show.asp`) is the
        // page's own routing, and probing every one of those would flood a WordPress site.
        if (name.contains('.')) return false
        if (name.isEmpty()) return false
        if (SEGMENT_NAME.matches(name)) return false
        return true
    }

    /**
     * The suspects to probe, best first: a URL whose path names a media endpoint ranks above a
     * generic one (`/api/episode/5`), and the page's first sightings win ties.
     */
    fun pick(urls: List<String>, max: Int = MAX_PROBES): List<String> =
        urls.distinct()
            .sortedByDescending { score(it) }
            .take(max)

    private fun score(url: String): Int {
        val path = url.substringBefore('?').lowercase()
        return if (MEDIA_WORDS.any { path.contains(it) }) 1 else 0
    }

    /**
     * What a probe answer means. The Content-Type is read here as an answer about *this URL*, so
     * a `video/mp4` on an extensionless endpoint is a whole file (a segment arrives as
     * `video/mp2t`/`video/iso.segment`, which is discarded); with no usable type — very common —
     * the first bytes decide: `#EXTM3U` is HLS, `<MPD` is DASH, `ftyp`/EBML/FLV are containers.
     */
    fun kindOf(contentType: String?, url: String, bytes: ByteArray?): MediaKind? {
        val type = contentType?.substringBefore(';')?.trim()?.lowercase()
        // No URL on purpose: a probe answers for an endpoint the URL classifier had no opinion
        // on, and passing the URL would make every `video/mp4` answer look ambiguous.
        val byType = type?.takeIf { it.isNotEmpty() }?.let { MediaMimeType.kindOf(it) }
        if (byType == MediaKind.SEGMENT) return null
        return byType ?: kindOfBytes(bytes)
    }

    /** Sniff the leading bytes of a response with no usable Content-Type. */
    fun kindOfBytes(bytes: ByteArray?): MediaKind? {
        if (bytes == null || bytes.size < 4) return null
        val head = String(bytes.copyOf(minOf(bytes.size, 256)), Charsets.ISO_8859_1)
            .trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        return when {
            head.startsWith("#EXTM3U") -> MediaKind.MANIFEST_HLS
            head.contains("<MPD") -> MediaKind.MANIFEST_DASH
            // ISO base media (MP4/MOV/fMP4): a size field then the 'ftyp' box at offset 4.
            head.length >= 8 && head.regionMatches(4, "ftyp", 0, 4) -> MediaKind.PROGRESSIVE
            // Matroska/WebM: the EBML magic.
            bytes.size >= 4 && bytes[0] == 0x1A.toByte() && bytes[1] == 0x45.toByte() &&
                bytes[2] == 0xDF.toByte() && bytes[3] == 0xA3.toByte() -> MediaKind.PROGRESSIVE
            head.startsWith("FLV") -> MediaKind.PROGRESSIVE
            else -> null
        }
    }
}
