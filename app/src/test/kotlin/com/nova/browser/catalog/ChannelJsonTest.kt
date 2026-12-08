package com.nova.browser.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelJsonTest {

    private val sample = """
        {"version":2,"channels":[
          {"id":"a","name":"قناة أ","logo":"https://x.net/a.png",
           "schedule":"https://cdn.net/channels/a.json"},
          {"id":"b","name":"بلا جدول","logo":""},
          {"id":"c","name":"","schedule":"https://cdn.net/channels/c.json"},
          {"id":"d","name":"جدول","logo":{"url":"https://x.net/d.png","animated":"https://x.net/d.gif",
             "anchor":"bottomLeft","left":12,"bottom":40,"size":110},
           "schedule":"https://cdn.net/channels/d.json"}
        ]}
    """

    @Test fun `parses the lineup and skips what cannot be played`() {
        val channels = ChannelJson.parse(sample)!!.channels
        assertEquals(2, channels.size)
        assertEquals("قناة أ", channels[0].name)
        assertEquals("https://x.net/a.png", channels[0].logo?.url)
        assertEquals("https://cdn.net/channels/a.json", channels[0].scheduleUrl)
        assertTrue("a channel with no schedule file is dropped", channels.none { it.id == "b" })
        assertTrue("a channel with no name is dropped", channels.none { it.id == "c" })
    }

    @Test fun `a logo object carries the placement, a logo string keeps the defaults`() {
        val channels = ChannelJson.parse(sample)!!.channels

        val a = channels[0].logo!!
        assertEquals("https://x.net/a.png", a.url)
        assertNull(a.animatedUrl)
        assertEquals(LogoAnchor.TOP_RIGHT, a.anchor)

        val d = channels[1].logo!!
        assertEquals("https://x.net/d.png", d.url)
        assertEquals("https://x.net/d.gif", d.animatedUrl)
        assertEquals(LogoAnchor.BOTTOM_LEFT, d.anchor)
        assertEquals(12, d.left)
        assertEquals(40, d.bottom)
        assertEquals(110, d.size)
    }

    @Test fun `a cover is read, and survives the round trip to the disk cache`() {
        val doc = """
            {"channels":[{"id":"a","name":"أ","schedule":"https://cdn.net/a.json",
              "logo":"https://x.net/a.png","cover":"https://x.net/a-cover.png"}]}
        """
        val catalog = ChannelJson.parse(doc)!!
        assertEquals("https://x.net/a-cover.png", catalog.channels[0].cover)
        val again = ChannelJson.parse(ChannelJson.toJson(catalog))!!
        assertEquals("https://x.net/a-cover.png", again.channels[0].cover)
        assertEquals("https://x.net/a.png", again.channels[0].logo?.url)
    }

    @Test fun `a channel without a cover keeps null`() {
        val doc = """{"channels":[{"id":"a","name":"أ","schedule":"https://cdn.net/a.json"}]}"""
        assertNull(ChannelJson.parse(doc)!!.channels[0].cover)
    }

    @Test fun `the clock is on unless the lineup file turns it off`() {
        val doc = """
            {"channels":[
              {"id":"a","name":"أ","schedule":"https://cdn.net/a.json"},
              {"id":"b","name":"ب","schedule":"https://cdn.net/b.json","clock":false}
            ]}
        """.trimIndent()
        val channels = ChannelJson.parse(doc)!!.channels
        assertEquals(true, channels[0].showClock)
        assertEquals(false, channels[1].showClock)
        // and it survives the cache round trip
        val again = ChannelJson.parse(ChannelJson.toJson(ChannelJson.parse(doc)!!))!!.channels
        assertEquals(false, again[1].showClock)
    }

    @Test fun `the episode chip is only on where the file asks, and survives the cache`() {
        val doc = """
            {"channels":[
              {"id":"a","name":"أ","schedule":"https://cdn.net/a.json"},
              {"id":"b","name":"ب","schedule":"https://cdn.net/b.json","episode":true}
            ]}
        """.trimIndent()
        val channels = ChannelJson.parse(doc)!!.channels
        assertEquals(false, channels[0].episode)
        assertEquals(true, channels[1].episode)
        val again = ChannelJson.parse(ChannelJson.toJson(ChannelJson.parse(doc)!!))!!.channels
        assertEquals(true, again[1].episode)
        assertEquals(false, again[0].episode)
    }

    @Test fun `nonsense margins are dropped, not applied`() {
        val doc = """
            {"channels":[{"id":"c","name":"ج","logo":{"url":"https://x.net/c.png","right":-5,"size":9999},
             "schedule":"https://cdn.net/c.json"}]}
        """.trimIndent()
        val logo = ChannelJson.parse(doc)!!.channels[0].logo!!
        assertNull(logo.right)
        assertNull(logo.size)
    }

    @Test fun `a lineup survives a round trip through the cache format`() {
        val parsed = ChannelJson.parse(sample)!!
        val again = ChannelJson.parse(ChannelJson.toJson(parsed))!!
        assertEquals(parsed.channels.map { it.id }, again.channels.map { it.id })
        assertEquals(
            parsed.channels.map { it.scheduleUrl to it.logo },
            again.channels.map { it.scheduleUrl to it.logo }
        )
    }

    @Test fun `not a channel list at all`() {
        assertNull(ChannelJson.parse("{\"sites\":[]}"))
        assertNull(ChannelJson.parse("not json"))
    }
}
