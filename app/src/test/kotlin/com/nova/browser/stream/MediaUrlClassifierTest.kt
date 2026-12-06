package com.nova.browser.stream

import com.nova.browser.stream.MediaUrlClassifier.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaUrlClassifierTest {

    @Test fun `classifies hls manifest ignoring query`() {
        assertEquals(MediaKind.MANIFEST_HLS, MediaUrlClassifier.classify("https://x.net/a/index.m3u8?h=1080"))
    }

    @Test fun `classifies dash subtitle and segment`() {
        assertEquals(MediaKind.MANIFEST_DASH, MediaUrlClassifier.classify("https://x.net/a.mpd"))
        assertEquals(MediaKind.SUBTITLE, MediaUrlClassifier.classify("https://x.net/fa.vtt"))
        assertEquals(MediaKind.SUBTITLE, MediaUrlClassifier.classify("https://x.net/fa.SRT"))
        assertEquals(MediaKind.SEGMENT, MediaUrlClassifier.classify("https://x.net/seg1.ts"))
        assertEquals(MediaKind.SEGMENT, MediaUrlClassifier.classify("https://x.net/seg1.m4s"))
    }

    @Test fun `classifies progressive video files`() {
        assertEquals(MediaKind.PROGRESSIVE, MediaUrlClassifier.classify("https://x.net/v/movie.mp4"))
        assertEquals(MediaKind.PROGRESSIVE, MediaUrlClassifier.classify("https://x.net/v/movie.m4v"))
        assertEquals(MediaKind.PROGRESSIVE, MediaUrlClassifier.classify("https://x.net/v/movie.webm"))
        assertEquals(MediaKind.PROGRESSIVE, MediaUrlClassifier.classify("https://x.net/v/movie.mkv"))
        assertEquals(MediaKind.PROGRESSIVE, MediaUrlClassifier.classify("https://x.net/v/movie.MP4?token=abc"))
    }

    @Test fun `classifies fragmented-mp4 segments as segments not progressive`() {
        assertEquals(MediaKind.SEGMENT, MediaUrlClassifier.classify("https://x.net/v/init.mp4"))
        assertEquals(MediaKind.SEGMENT, MediaUrlClassifier.classify("https://x.net/v/video-dashinit.mp4"))
        assertEquals(MediaKind.SEGMENT, MediaUrlClassifier.classify("https://x.net/v/seg-12.mp4"))
        assertEquals(MediaKind.SEGMENT, MediaUrlClassifier.classify("https://x.net/v/segment_3.m4v"))
        assertEquals(MediaKind.SEGMENT, MediaUrlClassifier.classify("https://x.net/v/chunk-0001.mp4"))
        assertEquals(MediaKind.SEGMENT, MediaUrlClassifier.classify("https://x.net/v/frag5.mp4"))
        assertEquals(MediaKind.SEGMENT, MediaUrlClassifier.classify("https://x.net/v/0001.mp4"))
        assertEquals(MediaKind.SEGMENT, MediaUrlClassifier.classify("https://x.net/v/1080p_00042.mp4"))
    }

    @Test fun `keeps ordinary movie filenames progressive`() {
        assertEquals(MediaKind.PROGRESSIVE, MediaUrlClassifier.classify("https://x.net/Solaris.1972.1080p.mp4"))
        assertEquals(MediaKind.PROGRESSIVE, MediaUrlClassifier.classify("https://x.net/initiation-rites.mp4"))
        assertEquals(MediaKind.PROGRESSIVE, MediaUrlClassifier.classify("https://x.net/the-fragile.webm"))
    }

    @Test fun `classifies everything else as other`() {
        assertEquals(MediaKind.OTHER, MediaUrlClassifier.classify("https://x.net/page.html"))
    }

    @Test fun `classifies extensionless hls markers in the path or query`() {
        assertEquals(MediaKind.MANIFEST_HLS, MediaUrlClassifier.classify("https://x.net/live?format=m3u8"))
        assertEquals(MediaKind.MANIFEST_HLS, MediaUrlClassifier.classify("https://x.net/hls/manifest?token=abc"))
        assertEquals(MediaKind.MANIFEST_HLS, MediaUrlClassifier.classify("https://x.net/play?type=playlist.m3u&id=7"))
        assertEquals(MediaKind.MANIFEST_HLS, MediaUrlClassifier.classify("https://x.net/playlist.m3u"))
        assertEquals(MediaKind.MANIFEST_HLS, MediaUrlClassifier.classify("https://x.net/hls/master?channel=mbc3"))
    }

    @Test fun `classifies extensionless dash markers in the path or query`() {
        assertEquals(MediaKind.MANIFEST_DASH, MediaUrlClassifier.classify("https://x.net/live?format=mpd"))
        assertEquals(MediaKind.MANIFEST_DASH, MediaUrlClassifier.classify("https://x.net/dash/manifest?type=mpd&token=abc"))
        assertEquals(MediaKind.MANIFEST_DASH, MediaUrlClassifier.classify("https://x.net/dash/manifest?token=abc"))
    }

    @Test fun `marker words never loosen the segment or file rules`() {
        // A real segment keeps its own kind even under an hls-looking path.
        assertEquals(MediaKind.SEGMENT, MediaUrlClassifier.classify("https://x.net/hls/seg1.ts"))
        assertEquals(MediaKind.SEGMENT, MediaUrlClassifier.classify("https://x.net/hls/init.mp4"))
        // Extension rules still win for whole files and ordinary pages.
        assertEquals(MediaKind.PROGRESSIVE, MediaUrlClassifier.classify("https://x.net/movie.mp4?format=m3u8"))
        assertEquals(MediaKind.OTHER, MediaUrlClassifier.classify("https://x.net/jumped?x=1"))
    }

    @Test fun `classifies extensionless format query values and index endpoints`() {
        assertEquals(MediaKind.MANIFEST_HLS, MediaUrlClassifier.classify("https://x.net/api/v1/live?format=hls&token=abc"))
        assertEquals(MediaKind.MANIFEST_HLS, MediaUrlClassifier.classify("https://x.net/api/video/77?type=m3u8"))
        assertEquals(MediaKind.MANIFEST_HLS, MediaUrlClassifier.classify("https://x.net/hls/12345/index?token=abc"))
        assertEquals(MediaKind.MANIFEST_DASH, MediaUrlClassifier.classify("https://x.net/api/vod/12?format=dash"))
    }

    @Test fun `format values are read as whole values only`() {
        // A token that merely contains "hls" is not a format, and an ordinary query is not media.
        assertEquals(MediaKind.OTHER, MediaUrlClassifier.classify("https://x.net/page?ref=hls123"))
        assertEquals(MediaKind.OTHER, MediaUrlClassifier.classify("https://x.net/page?token=abc&lang=ar"))
        assertEquals(MediaKind.PROGRESSIVE, MediaUrlClassifier.classify("https://x.net/v/movie.flv"))
    }

    @Test fun `flags ad hosts including subdomains`() {
        assertTrue(MediaUrlClassifier.isAdHost("https://pubads.g.doubleclick.net/x.m3u8"))
        assertTrue(MediaUrlClassifier.isAdHost("https://googlesyndication.com/a"))
        assertFalse(MediaUrlClassifier.isAdHost("https://cdn.andrei-tarkovsky.net/a.m3u8"))
    }

    @Test fun `recognises the older containers as whole files`() {
        assertEquals(MediaKind.PROGRESSIVE, MediaUrlClassifier.classify("https://x.net/v/movie.avi"))
        assertEquals(MediaKind.PROGRESSIVE, MediaUrlClassifier.classify("https://x.net/v/movie.wmv"))
        assertEquals(MediaKind.PROGRESSIVE, MediaUrlClassifier.classify("https://x.net/v/episode.rmvb"))
        assertEquals(MediaKind.PROGRESSIVE, MediaUrlClassifier.classify("https://x.net/v/solaris.m2ts"))
        assertEquals(MediaKind.PROGRESSIVE, MediaUrlClassifier.classify("https://x.net/v/clip.3gp?sig=1"))
        // The segment rules still win over the container list.
        assertEquals(MediaKind.SEGMENT, MediaUrlClassifier.classify("https://x.net/v/chunk-0001.m4v"))
    }
}
