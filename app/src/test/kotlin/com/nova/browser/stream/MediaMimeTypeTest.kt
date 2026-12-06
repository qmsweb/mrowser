package com.nova.browser.stream

import com.nova.browser.stream.MediaUrlClassifier.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaMimeTypeTest {

    @Test fun `maps an hls manifest`() {
        assertEquals("application/x-mpegURL", MediaMimeType.of("https://x.net/master.m3u8?k=1"))
    }

    @Test fun `maps a dash manifest`() {
        assertEquals("application/dash+xml", MediaMimeType.of("https://x.net/stream.mpd"))
    }

    @Test fun `leaves a progressive file unset so the player infers the container`() {
        assertNull(MediaMimeType.of("https://x.net/movie.mp4"))
        assertNull(MediaMimeType.of("https://x.net/movie.mkv"))
    }

    @Test fun `leaves an unknown url unset`() {
        assertNull(MediaMimeType.of("https://x.net/play?id=7"))
    }

    @Test fun `maps hls mime variants even on an extensionless endpoint`() {
        assertEquals(MediaKind.MANIFEST_HLS, MediaMimeType.kindOf("application/x-mpegURL"))
        assertEquals(MediaKind.MANIFEST_HLS, MediaMimeType.kindOf("application/vnd.apple.mpegurl; charset=utf-8"))
        assertEquals(MediaKind.MANIFEST_HLS, MediaMimeType.kindOf("audio/mpegurl", "https://x.net/live"))
        assertEquals(MediaKind.MANIFEST_HLS, MediaMimeType.kindOf("application/mpegurl", "https://x.net/play?id=7"))
        assertEquals(MediaKind.MANIFEST_HLS, MediaMimeType.kindOf("audio/x-mpegurl", "https://x.net/play?id=7"))
    }

    @Test fun `maps an flv file as progressive`() {
        assertEquals(MediaKind.PROGRESSIVE, MediaMimeType.kindOf("video/x-flv", "https://x.net/v/movie.flv"))
    }

    @Test fun `maps dash mime`() {
        assertEquals(MediaKind.MANIFEST_DASH, MediaMimeType.kindOf("application/dash+xml"))
        assertEquals(MediaKind.MANIFEST_DASH, MediaMimeType.kindOf("application/dash+xml", "https://x.net/manifest?token=1"))
    }

    @Test fun `maps progressive container mime types`() {
        assertEquals(MediaKind.PROGRESSIVE, MediaMimeType.kindOf("video/mp4", "https://x.net/movie.mp4"))
        assertEquals(MediaKind.PROGRESSIVE, MediaMimeType.kindOf("video/webm; codecs=vp9", "https://x.net/movie.webm"))
        assertEquals(MediaKind.PROGRESSIVE, MediaMimeType.kindOf("video/x-matroska", "https://x.net/movie.mkv"))
        assertEquals(MediaKind.PROGRESSIVE, MediaMimeType.kindOf("video/quicktime", "https://x.net/movie.m4v"))
        assertEquals(MediaKind.PROGRESSIVE, MediaMimeType.kindOf("video/mp4"))
        assertNull(MediaMimeType.kindOf("video/mp4", "https://x.net/live"))
        assertNull(MediaMimeType.kindOf("video/mp4", "https://x.net/v/init.mp4"))
    }

    @Test fun `a url read off the page's own video element is a whole file`() {
        val hint = MediaMimeType.ELEMENT_HINT
        // hls.js/dash.js swap the src for the manifest: still a manifest
        assertEquals(MediaKind.MANIFEST_HLS, MediaMimeType.kindOf(hint, "https://x.net/live/master.m3u8"))
        // an opaque CDN endpoint the page plays directly: a whole file, not a segment
        assertEquals(MediaKind.PROGRESSIVE, MediaMimeType.kindOf(hint, "https://cdn.net/media/8f3c1"))
        assertEquals(MediaKind.PROGRESSIVE, MediaMimeType.kindOf(hint, "https://cdn.net/v?file=abc"))
        // but a segment-shaped url stays a segment
        assertEquals(MediaKind.SEGMENT, MediaMimeType.kindOf(hint, "https://cdn.net/dash/seg-12"))
        assertEquals(MediaKind.SEGMENT, MediaMimeType.kindOf(hint, "https://cdn.net/v/init.mp4"))
    }

    @Test fun `octet-stream follows the url shape`() {
        assertEquals(MediaKind.PROGRESSIVE, MediaMimeType.kindOf("application/octet-stream", "https://x.net/movie.mp4"))
        assertEquals(MediaKind.SEGMENT, MediaMimeType.kindOf("application/octet-stream", "https://x.net/v/init.mp4"))
        assertEquals(MediaKind.SEGMENT, MediaMimeType.kindOf("application/octet-stream", "https://x.net/seg/12.ts"))
        assertEquals(MediaKind.SEGMENT, MediaMimeType.kindOf("application/octet-stream", "https://x.net/hls/seg12"))
        assertNull(MediaMimeType.kindOf("application/octet-stream", "https://x.net/play?id=7"))
    }

    @Test fun `maps segment mime types`() {
        assertEquals(MediaKind.SEGMENT, MediaMimeType.kindOf("video/mp2t"))
        assertEquals(MediaKind.SEGMENT, MediaMimeType.kindOf("video/iso.segment"))
    }

    @Test fun `an unknown mime has no opinion`() {
        assertNull(MediaMimeType.kindOf("text/html", "https://x.net/page.html"))
        assertNull(MediaMimeType.kindOf(null, "https://x.net/master.m3u8"))
        assertNull(MediaMimeType.kindOf(""))
    }

    @Test fun `an mse hint is its own kind, not a mime`() {
        assertEquals(MediaKind.MSE, MediaMimeType.kindOf("mse:video/mp4"))
        assertEquals(MediaKind.MSE, MediaMimeType.kindOf("mse:blob", "https://x.net/watch"))
        assertEquals(MediaKind.MSE, MediaMimeType.kindOf("MSE:AUDIO/MP4"))
    }

    @Test fun `recognises the older containers the player cannot decode`() {
        assertEquals(MediaKind.PROGRESSIVE, MediaMimeType.kindOf("video/x-msvideo", "https://x.net/v/movie.avi"))
        assertEquals(MediaKind.PROGRESSIVE, MediaMimeType.kindOf("video/x-ms-wmv", "https://x.net/v/movie.wmv"))
        assertEquals(MediaKind.PROGRESSIVE, MediaMimeType.kindOf("video/3gpp", "https://x.net/v/clip.3gp"))
    }
}
