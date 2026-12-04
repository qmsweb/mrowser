package com.nova.browser.channels

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsFeedTest {

    @Test fun `rss headlines come out clean`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0"><channel>
              <title>BBC Arabic</title>
              <item>
                <title><![CDATA[الجيش يعلن استهداف مسلحين قرب الحدود]]></title>
                <link>https://x/1</link>
              </item>
              <item><title>اقتصاد &amp; أسواق: ارتفاع طفيف</title></item>
            </channel></rss>
        """.trimIndent()
        assertEquals(
            listOf("الجيش يعلن استهداف مسلحين قرب الحدود", "اقتصاد & أسواق: ارتفاع طفيف"),
            NewsFeed.parse(xml)
        )
    }

    @Test fun `atom entries are read too`() {
        val xml = """
            <feed xmlns="http://www.w3.org/2005/Atom">
              <title>Feed</title>
              <entry><title>خبر أول</title><link href="https://x"/></entry>
              <entry><title type="html">خبر &lt;b&gt;ثانٍ&lt;/b&gt;</title></entry>
            </feed>
        """.trimIndent()
        assertEquals(listOf("خبر أول", "خبر ثانٍ"), NewsFeed.parse(xml))
    }

    @Test fun `markup inside a title is dropped`() {
        assertEquals("عاجل الآن", NewsFeed.clean("<![CDATA[عاجل <b>الآن</b>]]>"))
    }

    @Test fun `numeric entities are decoded`() {
        assertEquals("سؤال 'مهم'", NewsFeed.clean("سؤال &#39;مهم&#39;"))
    }

    @Test fun `duplicates are dropped and the list is capped`() {
        val items = (1..30).joinToString("") { "<item><title>خبر</title></item>" }
        val xml = "<rss><channel>$items</channel></rss>"
        assertEquals(listOf("خبر"), NewsFeed.parse(xml))
    }

    @Test fun `junk is an empty list, never a crash`() {
        assertTrue(NewsFeed.parse("not xml").isEmpty())
        assertTrue(NewsFeed.parse("").isEmpty())
    }
}
