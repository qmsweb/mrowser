package com.nova.browser.channels

import org.junit.Assert.assertEquals
import org.junit.Test

class TickerLayoutTest {

    private val density = 2f

    @Test fun `defaults become pixels`() {
        val insets = TickerLayout.resolve(OverlaySettings(), density, screenWidthPx = 1920)
        assertEquals(96, insets.leftPx)
        assertEquals(96, insets.rightPx)
        assertEquals(56, insets.bottomPx)
        assertEquals(104, insets.heightPx)
    }

    @Test fun `absurd values are clamped, not drawn off screen`() {
        val insets = TickerLayout.resolve(
            OverlaySettings(heightDp = 9999, bottomDp = 9999, leftDp = -50, rightDp = 9999),
            density,
            screenWidthPx = 1920
        )
        assertEquals(TickerLayout.MAX_HEIGHT_DP * 2, insets.heightPx)
        assertEquals(TickerLayout.MAX_MARGIN_DP * 2, insets.bottomPx)
        assertEquals(0, insets.leftPx)
    }

    @Test fun `two large side margins still leave a bar on screen`() {
        val width = 960
        val insets = TickerLayout.resolve(OverlaySettings(leftDp = 400, rightDp = 400), density, width)
        val bar = width - insets.leftPx - insets.rightPx
        assertEquals((width * TickerLayout.MIN_BAR_FRACTION).toInt(), bar)
        // The first side reached gives way first, and the bar keeps its minimum width.
        assertEquals(0, insets.leftPx)
    }

    @Test fun `a narrow screen keeps the bar at least a third wide`() {
        val insets = TickerLayout.resolve(OverlaySettings(leftDp = 40, rightDp = 40), 2f, 200)
        assertEquals(200 - (200 * TickerLayout.MIN_BAR_FRACTION).toInt(), insets.leftPx + insets.rightPx)
    }
}
