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
}
