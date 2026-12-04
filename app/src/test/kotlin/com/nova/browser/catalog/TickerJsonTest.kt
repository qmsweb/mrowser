package com.nova.browser.catalog

import com.nova.browser.channels.TickerMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TickerJsonTest {

    @Test fun `a full ticker block parses`() {
        val spec = TickerJson.parse(
            org.json.JSONObject(
                """{"enabled":true,"mode":"card","items":["خبر أول","خبر ثانٍ"],"feed":"https://x/rss.xml"}"""
            )
        )
        assertNotNull(spec)
        assertEquals(true, spec!!.enabled)
        assertEquals(TickerMode.CARD, spec.mode)
        assertEquals(listOf("خبر أول", "خبر ثانٍ"), spec.items)
        assertEquals("https://x/rss.xml", spec.feed)
    }

    @Test fun `a feed alone is enough`() {
        val spec = TickerJson.parse(org.json.JSONObject("""{"feed":"https://x/rss.xml"}"""))
        assertEquals("https://x/rss.xml", spec?.feed)
    }

    @Test fun `no text and no feed is no ticker`() {
        assertNull(TickerJson.parse(org.json.JSONObject("""{"enabled":true}""")))
        assertNull(TickerJson.parse(org.json.JSONObject("""{"items":[]}""")))
        assertNull(TickerJson.parse(null))
        assertNull(TickerJson.parse("https://x/rss.xml"))
    }

    @Test fun `a non-web feed is refused`() {
        assertNull(TickerJson.parse(org.json.JSONObject("""{"feed":"javascript:alert(1)","items":[]}""")))
    }

    @Test fun `the lineup keeps the ticker through its own cache`() {
        val json = """
            {"channels":[{"id":"a","name":"الأولى","schedule":"https://x/s.json",
            "ticker":{"enabled":true,"mode":"marquee","items":["خبر"],"feed":"https://x/f.xml"}}]}
        """.trimIndent()
        val parsed = ChannelJson.parse(json)
        val channel = parsed!!.channels.single()
        val roundTripped = ChannelJson.parse(ChannelJson.toJson(parsed))!!.channels.single()
        assertEquals(channel, roundTripped)
        assertEquals(TickerMode.MARQUEE, roundTripped.ticker?.mode)
        assertEquals(listOf("خبر"), roundTripped.ticker?.items)
    }

    @Test fun `a channel without a ticker stays without one`() {
        val parsed = ChannelJson.parse("""{"channels":[{"id":"b","name":"ب","schedule":"https://x/s.json"}]}""")
        assertNull(parsed!!.channels.single().ticker)
    }
}
