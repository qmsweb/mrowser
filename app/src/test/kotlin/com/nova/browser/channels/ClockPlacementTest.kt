package com.nova.browser.channels

import android.view.Gravity
import org.junit.Assert.assertEquals
import org.junit.Test

class ClockPlacementTest {

    @Test fun `the panel steps through the four corners and wraps both ways`() {
        assertEquals(ClockAnchor.BOTTOM_RIGHT, ClockPlacement.next(ClockAnchor.BOTTOM_LEFT, 1))
        assertEquals(ClockAnchor.TOP_LEFT, ClockPlacement.next(ClockAnchor.BOTTOM_RIGHT, 1))
        assertEquals(ClockAnchor.TOP_RIGHT, ClockPlacement.next(ClockAnchor.TOP_LEFT, 1))
        assertEquals(ClockAnchor.BOTTOM_LEFT, ClockPlacement.next(ClockAnchor.TOP_RIGHT, 1))

        assertEquals(ClockAnchor.TOP_RIGHT, ClockPlacement.next(ClockAnchor.BOTTOM_LEFT, -1))
        assertEquals(ClockAnchor.BOTTOM_LEFT, ClockPlacement.next(ClockAnchor.BOTTOM_LEFT, 0))
    }

    @Test fun `each corner maps to its gravity and margins`() {
        val bottomLeft = ClockPlacement.place(ClockAnchor.BOTTOM_LEFT, density = 2f)
        assertEquals(Gravity.BOTTOM or Gravity.LEFT, bottomLeft.gravity)
        assertEquals(56, bottomLeft.leftPx)
        assertEquals(48, bottomLeft.bottomPx)
        assertEquals(0, bottomLeft.topPx)
        assertEquals(0, bottomLeft.rightPx)

        val bottomRight = ClockPlacement.place(ClockAnchor.BOTTOM_RIGHT, density = 2f)
        assertEquals(Gravity.BOTTOM or Gravity.RIGHT, bottomRight.gravity)
        assertEquals(56, bottomRight.rightPx)
        assertEquals(48, bottomRight.bottomPx)
        assertEquals(0, bottomRight.leftPx)

        val topLeft = ClockPlacement.place(ClockAnchor.TOP_LEFT, density = 1f)
        assertEquals(Gravity.TOP or Gravity.LEFT, topLeft.gravity)
        assertEquals(28, topLeft.leftPx)
        assertEquals(24, topLeft.topPx)
        assertEquals(0, topLeft.bottomPx)

        val topRight = ClockPlacement.place(ClockAnchor.TOP_RIGHT, density = 1f)
        assertEquals(Gravity.TOP or Gravity.RIGHT, topRight.gravity)
        assertEquals(28, topRight.rightPx)
        assertEquals(24, topRight.topPx)
    }
}
