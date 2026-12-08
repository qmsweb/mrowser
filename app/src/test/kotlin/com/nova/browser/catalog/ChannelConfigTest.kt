package com.nova.browser.catalog

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelConfigTest {

    private val channel = Channel(
        id = "nelly",
        name = "نيللي وشريهان",
        logo = ChannelLogo(
            url = "https://x.net/nelly-2026-12.png",
            anchor = LogoAnchor.TOP_RIGHT,
            right = 32,
            top = 32,
            size = 96,
            onScreen = true
        ),
        cover = "https://x.net/nelly-2026-12.png",
        scheduleUrl = "https://x.net/channels/nelly.json",
        showClock = false,
        fill = VideoFill.FILL,
        episode = true
    )

    @Test fun `the same look compares equal`() {
        assertTrue(sameConfig(channel, channel.copy(name = "اسم آخر", scheduleUrl = "https://x.net/b.json")))
    }

    @Test fun `every on-air field is part of the comparison`() {
        assertFalse(sameConfig(channel, channel.copy(cover = "https://x.net/new.png")))
        assertFalse(sameConfig(channel, channel.copy(fill = VideoFill.ZOOM)))
        assertFalse(sameConfig(channel, channel.copy(showClock = true)))
        assertFalse(sameConfig(channel, channel.copy(episode = false)))

        val logo = channel.logo!!
        assertFalse(sameConfig(channel, channel.copy(logo = logo.copy(url = "https://x.net/other.png"))))
        assertFalse(sameConfig(channel, channel.copy(logo = logo.copy(animatedUrl = "https://x.net/a.gif"))))
        assertFalse(sameConfig(channel, channel.copy(logo = logo.copy(size = 120))))
        assertFalse(sameConfig(channel, channel.copy(logo = logo.copy(anchor = LogoAnchor.BOTTOM_LEFT))))
        assertFalse(sameConfig(channel, channel.copy(logo = logo.copy(right = 0))))
        assertFalse(sameConfig(channel, channel.copy(logo = logo.copy(onScreen = false))))
        assertFalse(sameConfig(channel, channel.copy(logo = null)))
    }
}
