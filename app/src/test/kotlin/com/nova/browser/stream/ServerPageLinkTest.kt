package com.nova.browser.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerPageLinkTest {

    /** The real embed page of one episode, saved as the host served it (a packed config). */
    private fun liiivideoFixture(): String =
        javaClass.getResourceAsStream("/stream/liiivideo-embed.html")!!
            .readBytes()
            .toString(Charsets.UTF_8)

    @Test fun `q-drama play pages are told apart from other urls`() {
        assertTrue(ServerPageLink.isServerPage("https://hd.q-drama.com/play.php?vid=b6c18d4"))
        assertTrue(ServerPageLink.isServerPage("https://hd.q-drama.com/watch.php?vid=b6c18d4"))
        assertTrue(ServerPageLink.isServerPage("  https://hd.q-drama.com/embed.php?vid=b6c18d4  "))
        assertFalse(ServerPageLink.isServerPage("https://hd.q-drama.com/series.php?id=nelly"))
        assertFalse(ServerPageLink.isServerPage("https://liiivideo.com/embed-abc123.html"))
        assertFalse(ServerPageLink.isServerPage(""))
    }

    @Test fun `the real servers array yields every escaped iframe url in order`() {
        val html = """
            <div class="embed_server">
            <iframe src="https://example.com/first.html"></iframe>
            </div>
            <script type="text/javascript">
            var servers = ["\n<iframe\nsrc=\"https:\/\/liiivideo.com\/embed-mx9hutwvqmjh.html\"\nframeborder=\"0\"\nallowfullscreen\nscrolling=\"no\">\n<\/iframe>","\n<iframe\nsrc=\"https:\/\/vidmoly.biz\/embed-lcn26e6j976t.html\"\nframeborder=\"0\"\nallowfullscreen\nscrolling=\"no\">\n<\/iframe>","\n<iframe\nsrc=\"https:\/\/vidara.to\/e\/vYvkrMygwzIEM\"\nframeborder=\"0\"\nallowfullscreen\nscrolling=\"no\">\n<\/iframe>"];
            </script>
        """.trimIndent()

        assertEquals(
            listOf(
                "https://liiivideo.com/embed-mx9hutwvqmjh.html",
                "https://vidmoly.biz/embed-lcn26e6j976t.html",
                "https://vidara.to/e/vYvkrMygwzIEM"
            ),
            ServerPageLink.embedUrlsFromHtml(html, "https://hd.q-drama.com/play.php?vid=b6c18d4")
        )
    }

    @Test fun `a relative or protocol-relative src is resolved and unsafe schemes are dropped`() {
        val html = """
            <script>
            var servers = ["<iframe src=\"/embed-rel.html\"></iframe>",
                           "<iframe src='//cdn.example/embed-a.html'></iframe>",
                           "<iframe src=\"javascript:alert(1)\"></iframe>",
                           "<iframe src=\"https://liiivideo.com/embed-abc.html\"></iframe>",
                           "<iframe src=\"https://liiivideo.com/embed-abc.html\"></iframe>"];
            </script>
        """.trimIndent()

        assertEquals(
            listOf(
                "https://hd.q-drama.com/embed-rel.html",
                "https://cdn.example/embed-a.html",
                "https://liiivideo.com/embed-abc.html"
            ),
            ServerPageLink.embedUrlsFromHtml(html, "https://hd.q-drama.com/play.php?vid=x")
        )
    }

    @Test fun `a watch page with plain iframes and no servers array still yields its sources`() {
        val html = """
            <html><body>
              <iframe width="640" src="https://vidmoly.biz/embed-lcn26e6j976t.html"></iframe>
              <iframe src="/embed-local.html"></iframe>
              <iframe src=https://anafast.org/embed-plain.html></iframe>
              <iframe src="data:text/html,no"></iframe>
            </body></html>
        """.trimIndent()

        assertEquals(
            listOf(
                "https://vidmoly.biz/embed-lcn26e6j976t.html",
                "https://hd.q-drama.com/embed-local.html",
                "https://anafast.org/embed-plain.html"
            ),
            ServerPageLink.embedUrlsFromHtml(html, "https://hd.q-drama.com/watch.php?vid=x")
        )
    }

    @Test fun `a servers array that is not strict JSON is read textually`() {
        val html = """
            <script>
            var servers = ['<iframe src="https://liiivideo.com/embed-x.html"></iframe>',
                           '<iframe src="https://vidmoly.biz/embed-y.html"></iframe>'];
            </script>
        """.trimIndent()

        assertEquals(
            listOf(
                "https://liiivideo.com/embed-x.html",
                "https://vidmoly.biz/embed-y.html"
            ),
            ServerPageLink.embedUrlsFromHtml(html, "https://hd.q-drama.com/play.php?vid=x")
        )
    }

    @Test fun `a servers array wins over unrelated iframes on the page`() {
        val html = """
            <iframe src="https://ads.example/banner.html"></iframe>
            <script>var servers = ["<iframe src=\"https://vidmoly.biz/embed-a.html\"></iframe>"];</script>
        """.trimIndent()

        assertEquals(
            listOf("https://vidmoly.biz/embed-a.html"),
            ServerPageLink.embedUrlsFromHtml(html, "https://hd.q-drama.com/play.php?vid=x")
        )
    }

    @Test fun `a page that is not a player yields nothing rather than crashing`() {
        assertEquals(emptyList<String>(), ServerPageLink.embedUrlsFromHtml("<html>Upgrade your account</html>"))
        assertEquals(emptyList<String>(), ServerPageLink.embedUrlsFromHtml(""))
        assertNull(ServerPageLink.streamFromHtml("<html>Upgrade your account</html>"))
    }

    @Test fun `an anafast-style plain m3u8 is extracted with its query intact`() {
        val html = """
            <script>
            jwplayer("vplayer").setup({
              sources: [{file:"https://afast-store2-lmy.cdnz.quest/hls2/03/00058/a_,l,n,.urlset/master.m3u8?t=abc&s=1&amp;e=18000"}],
              image: "https://afast-store2-lmy.cdnz.quest/poster.jpg"
            });
            </script>
        """.trimIndent()

        assertEquals(
            "https://afast-store2-lmy.cdnz.quest/hls2/03/00058/a_,l,n,.urlset/master.m3u8?t=abc&s=1&e=18000",
            ServerPageLink.streamFromHtml(html)
        )
    }

    @Test fun `an mp4plus-style progressive file is extracted`() {
        val html = """
            <script>
            jwplayer("vplayer").setup({
              sources: [{file:"https://aflam-store1-lfd.cdnz.quest/yh5/v.mp4",label:"480p"},
                        {file:"https://aflam-store1-lfd.cdnz.quest/yh5/v2.mp4",label:"320p"}]
            });
            </script>
        """.trimIndent()

        assertEquals(
            "https://aflam-store1-lfd.cdnz.quest/yh5/v.mp4",
            ServerPageLink.streamFromHtml(html)
        )
    }

    @Test fun `a packed liiivideo block still yields its signed manifest`() {
        val url = ServerPageLink.streamFromHtml(liiivideoFixture())!!
        assertTrue(url, url.startsWith("https://"))
        assertTrue(url, url.contains("/hls2/"))
        assertTrue(url, url.endsWith("master.m3u8?t=bmYc9mnVZ9-suoOsoVmhX5k9OPNDk_clEnklyS9Vhoc&s=1796644098&e=43200&v=727127&i=0.0&sp=0"))
    }

    @Test fun `a vidmoly-style plain config beside a packed block is not lost`() {
        // The packer block is not the stream here: the real URL is plain JWPlayer config next to
        // it. Expanding only the payload (the old behaviour) would throw the rest of the page away.
        val html = """
            <script>eval(function(p,a,c,k,e,d){e=function(c){return c};while(c--){if(k[c]){p=p.replace(new RegExp('\\b'+c.toString(a)+'\\b','g'),k[c])}}return p}('x("y").z({w:1})',36,123,'a|b'.split('|')))</script>
            <script>
            var playerInstance = jwplayer("vplayer").setup({
              sources: [{ file: 'https://prx-1590-for.vmnow.online/hls2/08/02470/x_n/master.m3u8?t=abc&s=1' }]
            });
            </script>
        """.trimIndent()

        assertEquals(
            "https://prx-1590-for.vmnow.online/hls2/08/02470/x_n/master.m3u8?t=abc&s=1",
            ServerPageLink.streamFromHtml(html)
        )
    }
}
