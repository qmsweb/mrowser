package com.nova.browser.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VideoFillTest {

    @Test fun `the documented keys are recognised`() {
        assertEquals(VideoFill.FIT, VideoFill.of("fit"))
        assertEquals(VideoFill.FILL, VideoFill.of("fill"))
        assertEquals(VideoFill.ZOOM, VideoFill.of("zoom"))
        assertEquals(VideoFill.STRETCH, VideoFill.of("stretch"))
        assertEquals(VideoFill.FIXED_WIDTH, VideoFill.of("width"))
        assertEquals(VideoFill.FIXED_HEIGHT, VideoFill.of("height"))
    }

    @Test fun `the spellings people actually write are tolerated`() {
        assertEquals(VideoFill.STRETCH, VideoFill.of(" Stretch_To_Fill "))
        assertEquals(VideoFill.FILL, VideoFill.of("cover"))
        assertEquals(VideoFill.FIT, VideoFill.of("FIT"))
    }

    @Test fun `anything else is no opinion, not a guess`() {
        assertNull(VideoFill.of(null))
        assertNull(VideoFill.of(""))
        assertNull(VideoFill.of("stretchy"))
    }

    @Test fun `a channel's fill survives the lineup cache`() {
        val json = """
            {"channels":[{"id":"a","name":"A","schedule":"https://x/s.json","fill":"stretch"}]}
        """.trimIndent()
        val parsed = ChannelJson.parse(json)!!
        assertEquals(VideoFill.STRETCH, parsed.channels.single().fill)
        val cached = ChannelJson.parse(ChannelJson.toJson(parsed))!!
        assertEquals(VideoFill.STRETCH, cached.channels.single().fill)
    }

    @Test fun `a channel without a fill keeps the player default`() {
        val parsed = ChannelJson.parse("""{"channels":[{"id":"b","name":"B","schedule":"https://x/s.json"}]}""")
        assertNull(parsed!!.channels.single().fill)
    }
}
