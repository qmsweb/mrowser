package com.nova.browser.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiiiLinkTest {

    /** The real embed page of one episode, saved as the host served it (a packed config). */
    private fun fixture(): String =
        javaClass.getResourceAsStream("/stream/liiivideo-embed.html")!!
            .readBytes()
            .toString(Charsets.UTF_8)

    @Test fun `a player page is told apart from a media url`() {
        assertTrue(LiiiLink.isPlayerPage("https://liiivideo.com/embed-b6dno3ffx6i9.html"))
        assertTrue(LiiiLink.isPlayerPage("  https://www.liiivideo.com/embed-abc123.html  "))
        assertFalse(LiiiLink.isPlayerPage("https://store2.example.cc/hls2/x/master.m3u8?t=1"))
        assertFalse(LiiiLink.isPlayerPage("https://www.dailymotion.com/video/x99cyrm"))
        assertFalse(LiiiLink.isPlayerPage(""))
    }

    @Test fun `the packed config is unpacked into the signed manifest url`() {
        val url = LiiiLink.streamFromHtml(fixture())!!
        assertTrue(url, url.startsWith("https://"))
        assertTrue(url, url.contains("/hls2/"))
        assertTrue(url, url.endsWith("master.m3u8?t=bmYc9mnVZ9-suoOsoVmhX5k9OPNDk_clEnklyS9Vhoc&s=1796644098&e=43200&v=727127&i=0.0&sp=0"))
    }

    @Test fun `a page that names nothing yields nothing`() {
        assertNull(LiiiLink.streamFromHtml("<html><body>Upgrade you account to watch videos</body></html>"))
        assertNull(LiiiLink.streamFromHtml(""))
    }

    @Test fun `html without a packed block is left as it is`() {
        val plain = "<html><script>var x = 1;</script></html>"
        assertEquals(plain, LiiiLink.unpack(plain))
    }

    @Test fun `a manifest that is plainly written is still found`() {
        val page = """<script>player = new Playerjs({id:"p",file:"https://cdn.example.cc/v/a.m3u8?t=x"});</script>"""
        assertEquals("https://cdn.example.cc/v/a.m3u8?t=x", LiiiLink.streamFromHtml(page))
    }
}
