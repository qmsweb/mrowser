package com.nova.browser.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelJsonTest {

    private val sample = """
        {"version":1,"channels":[
          {"id":"a","name":"قناة أ","logo":"https://x.net/a.png","schedule":[
            {"title":"ليل","start":"20:00","seconds":600,"url":"https://cdn.net/a.mp4"},
            {"title":"صباح","start":"08:00","seconds":600,"url":"https://cdn.net/b.m3u8"}
          ]},
          {"id":"b","name":"بلا جدول","schedule":[]},
          {"id":"c","name":"","schedule":[{"start":"09:00","url":"https://cdn.net/c.mp4"}]},
          {"id":"d","name":"جدول معطوب","schedule":[
            {"start":"9:30","url":"https://cdn.net/d.mp4"},
            {"start":"25:00","url":"https://cdn.net/e.mp4"},
            {"start":"10:00","url":"javascript:alert(1)"},
            {"start":"10:30","url":"https://cdn.net/f.mp4","seconds":0}
          ]}
        ]}
    """

    @Test fun `parses the lineup and skips what cannot be played`() {
        val catalog = ChannelJson.parse(sample)
        assertNotNull(catalog)
        val channels = catalog!!.channels
        assertEquals(2, channels.size)
        assertEquals("قناة أ", channels[0].name)
        assertEquals("https://x.net/a.png", channels[0].logo?.url)
        // slots come back sorted by their start, whatever order the file used
        assertEquals(listOf(480, 1200), channels[0].slots.map { it.startMinute })

        val broken = channels[1]
        assertEquals("جدول معطوب", broken.name)
        assertEquals(2, broken.slots.size)
        assertEquals("https://cdn.net/f.mp4", broken.slots[1].url)
        assertEquals(ChannelJson.DEFAULT_SLOT_SECONDS, broken.slots[1].seconds)
        assertTrue("a channel with no playable slot is dropped", channels.none { it.id == "b" })
        assertTrue("a channel with no name is dropped", channels.none { it.id == "c" })
    }

    @Test fun `a logo object carries the placement, a logo string keeps the defaults`() {
        val doc = """
            {"channels":[
              {"id":"a","name":"أ","logo":{"url":"https://x.net/a.png","animated":"https://x.net/a.gif",
                 "anchor":"bottomLeft","left":12,"bottom":40,"size":110},
               "schedule":[{"start":"00:00","url":"https://cdn.net/a.mp4"}]},
              {"id":"b","name":"ب","logo":"https://x.net/b.png",
               "schedule":[{"start":"00:00","url":"https://cdn.net/b.mp4"}]},
              {"id":"c","name":"ج","logo":{"url":"https://x.net/c.png","right":-5,"size":9999},
               "schedule":[{"start":"00:00","url":"https://cdn.net/c.mp4"}]}
            ]}
        """.trimIndent()
        val channels = ChannelJson.parse(doc)!!.channels

        val a = channels[0].logo!!
        assertEquals("https://x.net/a.png", a.url)
        assertEquals("https://x.net/a.gif", a.animatedUrl)
        assertEquals(LogoAnchor.BOTTOM_LEFT, a.anchor)
        assertEquals(12, a.left)
        assertEquals(40, a.bottom)
        assertEquals(110, a.size)

        assertEquals(LogoAnchor.TOP_RIGHT, channels[1].logo!!.anchor)
        assertEquals(null, channels[1].logo!!.animatedUrl)

        // nonsense margins are dropped, not applied
        assertEquals(null, channels[2].logo!!.right)
        assertEquals(null, channels[2].logo!!.size)
    }

    @Test fun `minutes of day`() {
        assertEquals(510, ChannelJson.minutesOf("08:30"))
        assertEquals(510, ChannelJson.minutesOf(" 8:30 "))
        assertEquals(0, ChannelJson.minutesOf("00:00"))
        assertEquals(1439, ChannelJson.minutesOf("23:59"))
        assertNull(ChannelJson.minutesOf("24:00"))
        assertNull(ChannelJson.minutesOf("8"))
        assertNull(ChannelJson.minutesOf(""))
        assertNull(ChannelJson.minutesOf(null))
    }

    @Test fun `a lineup survives a round trip through the cache format`() {
        val parsed = ChannelJson.parse(sample)!!
        val again = ChannelJson.parse(ChannelJson.toJson(parsed))!!
        assertEquals(parsed.channels.map { it.id }, again.channels.map { it.id })
        assertEquals(
            parsed.channels.flatMap { c -> c.slots.map { it.startMinute to it.url } },
            again.channels.flatMap { c -> c.slots.map { it.startMinute to it.url } }
        )
    }

    @Test fun `not a channel list at all`() {
        assertNull(ChannelJson.parse("{\"sites\":[]}"))
        assertNull(ChannelJson.parse("not json"))
    }
}
