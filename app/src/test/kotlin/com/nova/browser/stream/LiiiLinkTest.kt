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

    /** A page with one packed block, the way the packer writes it. */
    private fun packed(payload: String, base: Int, words: List<String>): String =
        """<html><script>eval(function(p,a,c,k,e,d){while(c--)if(k[c])p=p.replace(new RegExp('\\b'+c.toString(a)+'\\b','g'),k[c]);return p}('$payload',$base,${words.size},'${words.joinToString("|")}'.split('|')))</script></html>"""

    @Test fun `a base 62 block decodes its upper case digits`() {
        // 'A' is 36 in the packer's alphabet (0-9, a-z, A-Z), not a letter to skip.
        val words = (0 until 37).map { "w$it" }.toMutableList().also {
            it[36] = "https://cdn.example.cc/hls2/master.m3u8?t=AbC"
        }
        val page = packed("""file:"A"""", 62, words)
        assertEquals("https://cdn.example.cc/hls2/master.m3u8?t=AbC", LiiiLink.streamFromHtml(page))
    }

    @Test fun `a base 61 block uses the truncated alphabet`() {
        // 61 characters stop at 'Y'; 'Z' is outside the alphabet and must stay as it is.
        val words = (0 until 61).map { "w$it" }.toMutableList().also {
            it[60] = "https://cdn.example.cc/hls2/one/master.m3u8"
        }
        val page = packed("""file:"Y", other:"Z"""", 61, words)
        assertEquals("https://cdn.example.cc/hls2/one/master.m3u8", LiiiLink.streamFromHtml(page))
        assertTrue(LiiiLink.unpack(page).contains("""other:"Z""""))
    }

    @Test fun `a base 36 block still decodes`() {
        val words = (0 until 123).map { "w$it" }.toMutableList().also {
            it[10] = "https://cdn.example.cc/hls2/two/master.m3u8"
        }
        val page = packed("""file:"a"""", 36, words)
        assertEquals("https://cdn.example.cc/hls2/two/master.m3u8", LiiiLink.streamFromHtml(page))
    }

    @Test fun `an out of range radix leaves the page untouched`() {
        val page = packed("""file:"a"""", 99, listOf("w0", "w1", "w2"))
        assertEquals(page, LiiiLink.unpack(page))
        assertNull(LiiiLink.streamFromHtml(page))
    }

    @Test fun `a token outside the packer alphabet stays as it is`() {
        // Base 36 has no upper case digits: 'A' is not a word, while 'a' is (index 10).
        val words = (0 until 11).map { "w$it" }.toMutableList().also {
            it[10] = "https://cdn.example.cc/hls2/three/master.m3u8"
        }
        val page = packed("""file:"A", other:"a"""", 36, words)
        val expanded = LiiiLink.unpack(page)
        assertTrue(expanded.contains("""file:"A""""))
        assertEquals("https://cdn.example.cc/hls2/three/master.m3u8", LiiiLink.streamFromHtml(page))
    }
}
