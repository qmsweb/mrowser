package com.nova.browser.catalog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LogoPlacementTest {

    private val logo = ChannelLogo("https://x.net/a.png")

    @Test fun `the defaults are the placement every channel had before`() {
        val r = LogoPlacement.resolve(null, density = 2f)
        assertEquals(LogoAnchor.TOP_RIGHT, r.anchor)
        assertEquals(2 * LogoPlacement.DEFAULT_MARGIN_DP, r.rightPx)
        assertEquals(2 * LogoPlacement.DEFAULT_MARGIN_DP, r.topPx)
        assertEquals(2 * LogoPlacement.DEFAULT_SIZE_DP, r.widthPx)
        // a right/top anchor leaves the opposite edges to the gravity
        assertEquals(0, r.leftPx)
        assertEquals(0, r.bottomPx)
    }

    @Test fun `each anchor pins its own pair of edges`() {
        val bottomLeft = LogoPlacement.resolve(
            logo.copy(anchor = LogoAnchor.BOTTOM_LEFT, left = 10, bottom = 20, right = 30, top = 40),
            density = 1f
        )
        assertEquals(LogoAnchor.BOTTOM_LEFT, bottomLeft.anchor)
        assertEquals(10, bottomLeft.leftPx)
        assertEquals(20, bottomLeft.bottomPx)
        assertEquals(0, bottomLeft.rightPx)
        assertEquals(0, bottomLeft.topPx)

        val topLeft = LogoPlacement.resolve(logo.copy(anchor = LogoAnchor.TOP_LEFT), density = 1f)
        assertEquals(LogoPlacement.DEFAULT_MARGIN_DP, topLeft.leftPx)
        assertEquals(LogoPlacement.DEFAULT_MARGIN_DP, topLeft.topPx)
    }

    @Test fun `a given margin replaces only its own edge`() {
        val r = LogoPlacement.resolve(logo.copy(top = 64), density = 1f)
        assertEquals(64, r.topPx)
        assertEquals(LogoPlacement.DEFAULT_MARGIN_DP, r.rightPx)
    }

    @Test fun `a size in dp becomes pixels`() {
        val r = LogoPlacement.resolve(logo.copy(size = 110), density = 3f)
        assertEquals(330, r.widthPx)
    }

    @Test fun `a 4-3 picture on a 16-9 panel is pillarboxed`() {
        // 1920x1080 view, 640x480 video: the picture is 1440 wide and centred, 240 black each side.
        val f = LogoPlacement.videoFrame(1920f, 1080f, 640, 480)
        assertEquals(240f, f.left, 0.01f)
        assertEquals(1680f, f.right, 0.01f)
        assertEquals(0f, f.top, 0.01f)
        assertEquals(1080f, f.bottom, 0.01f)
    }

    @Test fun `a widescreen film on a 16-9 panel is letterboxed`() {
        // 2.39:1 on 1920x1080: 803 high, ~138 black top and bottom.
        val f = LogoPlacement.videoFrame(1920f, 1080f, 2048, 858)
        assertEquals(0f, f.left, 0.01f)
        assertEquals(1920f, f.right, 0.01f)
        assertEquals((1080f - 1920f / (2048f / 858f)) / 2f, f.top, 0.5f)
    }

    @Test fun `a matching picture fills the view`() {
        val f = LogoPlacement.videoFrame(1920f, 1080f, 1920, 1080)
        assertEquals(0f, f.left, 0.01f)
        assertEquals(1920f, f.right, 0.01f)
        assertEquals(1080f, f.bottom, 0.01f)
    }

    @Test fun `an unmeasured picture falls back to the whole view`() {
        val f = LogoPlacement.videoFrame(1280f, 720f, 0, 0)
        assertEquals(0f, f.left, 0.01f)
        assertEquals(1280f, f.right, 0.01f)
        assertEquals(720f, f.bottom, 0.01f)
    }

    @Test fun `a bottom-right logo lands inside a pillarboxed picture, on the right`() {
        // Spacetoon's case: 4:3 episode, 1920x1080 view, 110px logo, 28px margin.
        val f = LogoPlacement.videoFrame(1920f, 1080f, 640, 480)
        val spot = LogoPlacement.spot(
            anchor = LogoAnchor.BOTTOM_RIGHT,
            frame = f,
            sizePx = 110,
            rightPx = 28,
            bottomPx = 28
        )
        assertEquals(1680 - 110 - 28, spot.x)
        assertEquals(1080 - 110 - 28, spot.y)
        // and that is on the right-hand side of the screen, not the left
        assertTrue(spot.x > 1920 / 2)
    }

    @Test fun `a top-left logo lands inside the picture's left edge`() {
        val f = LogoPlacement.videoFrame(1920f, 1080f, 640, 480)
        val spot = LogoPlacement.spot(LogoAnchor.TOP_LEFT, f, 110, leftPx = 28, topPx = 28)
        assertEquals(240 + 28, spot.x)
        assertEquals(28, spot.y)
    }
}
