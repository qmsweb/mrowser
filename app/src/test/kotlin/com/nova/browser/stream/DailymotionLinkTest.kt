package com.nova.browser.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DailymotionLinkTest {

    @Test fun `the id survives every shape of a watch link`() {
        assertEquals("x99cyrm", DailymotionLink.videoId("https://www.dailymotion.com/video/x99cyrm"))
        assertEquals("x99cyrm", DailymotionLink.videoId("https://dailymotion.com/video/x99cyrm?playlist=x123"))
        assertEquals("x99cyrm", DailymotionLink.videoId("https://www.dailymotion.com/embed/video/x99cyrm"))
        assertEquals("x99cyrm", DailymotionLink.videoId("https://dai.ly/x99cyrm"))
        assertEquals("x99cyrm", DailymotionLink.videoId("  https://www.dailymotion.com/video/x99cyrm/  "))
    }

    @Test fun `other links are left alone so the player gets them as they are`() {
        assertNull(DailymotionLink.videoId("https://ccdko80.com/videos/pbs1/01.mp4"))
        assertNull(DailymotionLink.videoId("https://www.youtube.com/watch?v=x99cyrm"))
        assertNull(DailymotionLink.videoId(""))
        // A page that only mentions the host in a query is not a video page.
        assertNull(DailymotionLink.videoId("https://example.com/?ref=dailymotion.com"))
    }

    @Test fun `the adaptive manifest is preferred over the numbered qualities`() {
        val json = """
            {"qualities":{
              "480":[{"type":"video/mp4","url":"https://cdn/x480.mp4"}],
              "720":[{"type":"video/mp4","url":"https://cdn/x720.mp4"}],
              "auto":[{"type":"application/x-mpegURL","url":"https://cdn/x.m3u8?sec=abc"}]
            }}
        """
        assertEquals("https://cdn/x.m3u8?sec=abc", DailymotionLink.playableUrl(json))
    }

    @Test fun `without auto the best mp4 wins`() {
        val json = """
            {"qualities":{
              "380":[{"type":"video/mp4","url":"https://cdn/x380.mp4"}],
              "720":[{"type":"video/mp4","url":"https://cdn/x720.mp4"}]
            }}
        """
        assertEquals("https://cdn/x720.mp4", DailymotionLink.playableUrl(json))
    }

    @Test fun `an answer with no stream is no stream`() {
        assertNull(DailymotionLink.playableUrl("""{"error":{"code":400}}"""))
        assertNull(DailymotionLink.playableUrl("""{"qualities":{}}"""))
        assertNull(DailymotionLink.playableUrl("""{"qualities":{"auto":[{"type":"text/html","url":"https://x/y"}]}}"""))
        assertNull(DailymotionLink.playableUrl("not json"))
    }

    @Test fun `only Dailymotion's own hosts get its player's headers`() {
        assertEquals(true, DailymotionLink.isCdnHost("https://cdndirector.dailymotion.com/cdn/manifest/video/x.m3u8?sec=a"))
        assertEquals(true, DailymotionLink.isCdnHost("https://s1.dmcdn.net/v/abc/x720"))
        assertEquals(false, DailymotionLink.isCdnHost("https://ccdko80.com/videos/pbs1/01.mp4"))
        assertEquals(false, DailymotionLink.isCdnHost("https://notdailymotion.com/x.m3u8"))
        assertEquals(false, DailymotionLink.isCdnHost("nonsense"))
        assertEquals("https://www.dailymotion.com/", DailymotionLink.requestHeaders()["Referer"])
    }

    @Test fun `the metadata endpoint names the video`() {
        assertEquals(
            "https://www.dailymotion.com/player/metadata/video/x99cyrm",
            DailymotionLink.metadataUrl("x99cyrm")
        )
    }
}
