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

    @Test fun `a schedule-only ticker with the channel's colours parses`() {
        val spec = TickerJson.parse(
            org.json.JSONObject(
                """{"enabled":true,"mode":"card","scheduleCards":true,"bg":"#102A56","fg":"#FFD54F","items":["رسالة"]}"""
            )
        )
        assertEquals(true, spec!!.scheduleCards)
        assertEquals(0xFF102A56.toInt(), spec.bgColor)
        assertEquals(0xFFFFD54F.toInt(), spec.textColor)
    }

    @Test fun `a ticker that only plays the guide is still a ticker`() {
        val spec = TickerJson.parse(org.json.JSONObject("""{"scheduleCards":true}"""))
        assertEquals(true, spec?.scheduleCards)
    }

    @Test fun `only a real hex colour is a colour`() {
        assertNull(TickerJson.colorOf("blue"))
        assertNull(TickerJson.colorOf("#12345"))
        assertEquals(0xFF102A56.toInt(), TickerJson.colorOf("#102A56"))
        assertEquals(0x80102A56.toInt(), TickerJson.colorOf("#80102A56"))
    }

    /**
     * The file the app actually serves: Spacetoon's bar is off (the channel asked for it hidden),
     * but stays a scrolling marquee with the guide when the viewer turns it on — it must not fall
     * back to the card deck. The file is edited by hand, so a silent flip would only show on a TV.
     */
    @Test fun `the shipped Spacetoon bar is off but still a marquee`() {
        val file = java.io.File("../catalog/channels.json")
            .takeIf { it.exists() } ?: java.io.File("catalog/channels.json")
        val channels = ChannelJson.parse(file.readText())!!.channels
        val spacetoon = channels.single { it.id == "spacetoon" }
        assertEquals(TickerMode.MARQUEE, spacetoon.ticker?.mode)
        assertEquals(true, spacetoon.ticker?.scheduleCards)
        assertEquals(false, spacetoon.ticker?.enabled)
    }
}
