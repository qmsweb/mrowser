package com.nova.browser.catalog

/**
 * Turns a channel's logo placement into pixels. Pure: the activity maps [LogoAnchor] to a
 * `Gravity` constant and applies the numbers, so the defaults and the clamps are testable here.
 *
 * Defaults are the placement every channel had before placements existed: pinned 28dp from the
 * top-right, 96dp wide. A margin given for an edge replaces that edge's default; the other axis
 * keeps its default so a file that only says `"top": 64` still lands sensibly.
 */
object LogoPlacement {

    const val DEFAULT_MARGIN_DP = 28
    const val DEFAULT_SIZE_DP = 96

    data class Resolved(
        val anchor: LogoAnchor,
        val leftPx: Int,
        val topPx: Int,
        val rightPx: Int,
        val bottomPx: Int,
        val widthPx: Int
    )

    fun resolve(logo: ChannelLogo?, density: Float): Resolved {
        val anchor = logo?.anchor ?: LogoAnchor.TOP_RIGHT
        val size = px(logo?.size ?: DEFAULT_SIZE_DP, density)
        val right = px(logo?.right ?: DEFAULT_MARGIN_DP, density)
        val left = px(logo?.left ?: DEFAULT_MARGIN_DP, density)
        val top = px(logo?.top ?: DEFAULT_MARGIN_DP, density)
        val bottom = px(logo?.bottom ?: DEFAULT_MARGIN_DP, density)
        return when (anchor) {
            LogoAnchor.TOP_RIGHT -> Resolved(anchor, 0, top, right, 0, size)
            LogoAnchor.TOP_LEFT -> Resolved(anchor, left, top, 0, 0, size)
            LogoAnchor.BOTTOM_RIGHT -> Resolved(anchor, 0, 0, right, bottom, size)
            LogoAnchor.BOTTOM_LEFT -> Resolved(anchor, left, 0, 0, bottom, size)
        }
    }

    private fun px(dp: Int, density: Float): Int = (dp.coerceAtLeast(0) * density).toInt()

    /** A placed logo: top-left corner in the parent's pixels. */
    data class Spot(val x: Int, val y: Int)

    /** Where the picture sits inside the player view under media3's "fit" resize mode. */
    data class Frame(val left: Float, val top: Float, val right: Float, val bottom: Float)

    /**
     * The logo's top-left corner inside [frame] for [anchor]. Right/bottom anchors are measured
     * from the picture's own edges, so a pillarboxed channel keeps its bug inside the picture.
     */
    fun spot(
        anchor: LogoAnchor,
        frame: Frame,
        sizePx: Int,
        leftPx: Int = 0,
        topPx: Int = 0,
        rightPx: Int = 0,
        bottomPx: Int = 0
    ): Spot {
        val x = when (anchor) {
            LogoAnchor.TOP_RIGHT, LogoAnchor.BOTTOM_RIGHT ->
                (frame.right - sizePx - rightPx).coerceAtLeast(frame.left)
            LogoAnchor.TOP_LEFT, LogoAnchor.BOTTOM_LEFT ->
                (frame.left + leftPx).coerceAtMost(frame.right - sizePx)
        }
        val y = when (anchor) {
            LogoAnchor.TOP_RIGHT, LogoAnchor.TOP_LEFT ->
                (frame.top + topPx).coerceAtMost(frame.bottom - sizePx)
            LogoAnchor.BOTTOM_RIGHT, LogoAnchor.BOTTOM_LEFT ->
                (frame.bottom - sizePx - bottomPx).coerceAtLeast(frame.top)
        }
        return Spot(x.toInt(), y.toInt())
    }

    /**
     * The video's rect on screen. A 4:3 episode on a 16:9 panel is pillarboxed (bars left and
     * right), a 2.39:1 film on the same panel is letterboxed (bars top and bottom); the logo is
     * pinned to this rect so it sits inside the picture, never in the black beside it.
     */
    fun videoFrame(
        viewWidth: Float,
        viewHeight: Float,
        videoWidth: Int,
        videoHeight: Int,
        pixelRatio: Float = 1f
    ): Frame {
        if (viewWidth <= 0f || viewHeight <= 0f || videoWidth <= 0 || videoHeight <= 0) {
            return Frame(0f, 0f, viewWidth, viewHeight)
        }
        val aspect = (videoWidth * pixelRatio) / videoHeight
        if (aspect <= 0f) return Frame(0f, 0f, viewWidth, viewHeight)
        return if (viewWidth / viewHeight > aspect) {
            val w = viewHeight * aspect
            val left = (viewWidth - w) / 2f
            Frame(left, 0f, left + w, viewHeight)
        } else {
            val h = viewWidth / aspect
            val top = (viewHeight - h) / 2f
            Frame(0f, top, viewWidth, top + h)
        }
    }
}
