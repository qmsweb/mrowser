package com.nova.browser.stream

import com.nova.browser.web.UrlHost

/**
 * Pure: the three parts of a sniffed source's menu label — "HLS · cdn.example.com ·
 * master.m3u8". The kind is what the player will use (HLS, DASH, or a progressive file,
 * which the menu calls MP4), not the URL's extension.
 */
object SourceLabel {

    fun kind(url: String): String = when (MediaUrlClassifier.classify(url)) {
        MediaUrlClassifier.MediaKind.MANIFEST_HLS -> "HLS"
        MediaUrlClassifier.MediaKind.MANIFEST_DASH -> "DASH"
        else -> "MP4"
    }

    fun host(url: String): String = UrlHost.of(url) ?: url

    fun file(url: String): String {
        val path = url.substringBefore('?').substringBefore('#')
        return path.substringAfterLast('/', "").ifEmpty { host(url) }
    }
}
