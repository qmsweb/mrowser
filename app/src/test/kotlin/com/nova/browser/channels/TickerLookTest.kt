package com.nova.browser.channels

import com.nova.browser.catalog.TickerSpec
import org.junit.Assert.assertEquals
import org.junit.Test

class TickerLookTest {

    private val spec = TickerSpec(
        enabled = true,
        mode = TickerMode.CARD,
        scheduleCards = true,
        bgColor = 0xFF102A56.toInt(),
        textColor = 0xFFFFD54F.toInt(),
        font = TickerFont.SYSTEM,
        textSizeSp = 16,
        heightDp = 40,
        bottomDp = 20,
        leftDp = 44,
        rightDp = 44,
        speedDp = 70,
        holdSeconds = 6
    )

    @Test fun `the channel file styles the bar until the viewer touches it`() {
        val look = TickerLook.resolve(OverlaySettings(), spec)
        assertEquals(0xFF102A56.toInt(), look.bgColor)
        assertEquals(0xFFFFD54F.toInt(), look.textColor)
        assertEquals(TickerFont.SYSTEM, look.font)
        assertEquals(16, look.textSizeSp)
        assertEquals(40, look.heightDp)
        assertEquals(20, look.bottomDp)
        assertEquals(44, look.leftDp)
        assertEquals(70, look.speedDp)
    }

    @Test fun `the viewer's own settings win once they are custom`() {
        val own = OverlaySettings(custom = true, heightDp = 64, textSizeSp = 26, bgColor = 0xFF000000.toInt())
        val look = TickerLook.resolve(own, spec)
        assertEquals(64, look.heightDp)
        assertEquals(26, look.textSizeSp)
        assertEquals(0xFF000000.toInt(), look.bgColor)
        // Untouched-by-the-panel fields still come from the viewer's own snapshot.
        assertEquals(48, look.leftDp)
    }

    @Test fun `no channel spec leaves the app defaults`() {
        val look = TickerLook.resolve(OverlaySettings(), null)
        assertEquals(52, look.heightDp)
        assertEquals(20, look.textSizeSp)
        assertEquals(OverlaySettings.DEFAULT_BG, look.bgColor)
    }

    @Test fun `the panel opens on what is already drawn`() {
        val seeded = TickerLook.seed(OverlaySettings(), spec)
        assertEquals(40, seeded.heightDp)
        assertEquals(16, seeded.textSizeSp)
        assertEquals(0xFF102A56.toInt(), seeded.bgColor)
        // And it is not "custom" until a press happens.
        assertEquals(false, seeded.custom)
    }

    @Test fun `opacity keeps the colour's own alpha at 100 percent`() {
        val color = 0xE6102A56.toInt()
        assertEquals(color, TickerLook.opaque(color, 100))
        assertEquals(0x7F102A56, TickerLook.opaque(color, 50))
        assertEquals(0x00102A56, TickerLook.opaque(color, 0))
    }

    @Test fun `a typo cannot draw the bar off screen`() {
        val look = TickerLook.resolve(OverlaySettings(custom = true, heightDp = 5000, textSizeSp = 999), spec)
        assertEquals(TickerLayout.MAX_HEIGHT_DP, look.heightDp)
        assertEquals(TickerLayout.MAX_TEXT_SP, look.textSizeSp)
    }
}
