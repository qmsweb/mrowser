package com.nova.browser.channels

/**
 * The four screen corners the clock can sit in, in the order the settings row cycles them.
 */
enum class ClockAnchor { BOTTOM_LEFT, BOTTOM_RIGHT, TOP_LEFT, TOP_RIGHT }

/**
 * Turns a [ClockAnchor] into the clock's gravity and margins. Pure, so the order the panel steps
 * through and the corner each choice really lands in are unit-tested without a device.
 *
 * The gravity values are `android.view.Gravity`'s own (the activity assigns them straight to the
 * view's `FrameLayout.LayoutParams`), and the margins are the ones the layout was born with: 28dp
 * from the side edge, 24dp from the top or bottom one.
 */
object ClockPlacement {

    const val SIDE_MARGIN_DP = 28
    const val VERTICAL_MARGIN_DP = 24

    private const val GRAVITY_TOP = 0x30
    private const val GRAVITY_BOTTOM = 0x50
    private const val GRAVITY_LEFT = 0x03
    private const val GRAVITY_RIGHT = 0x05

    data class Placement(
        val anchor: ClockAnchor,
        val gravity: Int,
        val leftPx: Int,
        val topPx: Int,
        val rightPx: Int,
        val bottomPx: Int
    )

    fun place(anchor: ClockAnchor, density: Float): Placement {
        val side = px(SIDE_MARGIN_DP, density)
        val vertical = px(VERTICAL_MARGIN_DP, density)
        return when (anchor) {
            ClockAnchor.BOTTOM_LEFT ->
                Placement(anchor, GRAVITY_BOTTOM or GRAVITY_LEFT, side, 0, 0, vertical)
            ClockAnchor.BOTTOM_RIGHT ->
                Placement(anchor, GRAVITY_BOTTOM or GRAVITY_RIGHT, 0, 0, side, vertical)
            ClockAnchor.TOP_LEFT ->
                Placement(anchor, GRAVITY_TOP or GRAVITY_LEFT, side, vertical, 0, 0)
            ClockAnchor.TOP_RIGHT ->
                Placement(anchor, GRAVITY_TOP or GRAVITY_RIGHT, 0, vertical, side, 0)
        }
    }

    /** The next corner [step] places along (LEFT is -1, RIGHT is +1), wrapping at both ends. */
    fun next(anchor: ClockAnchor, step: Int): ClockAnchor {
        val order = ClockAnchor.values()
        val i = order.indexOf(anchor).let { if (it < 0) 0 else it }
        return order[((i + step) % order.size + order.size) % order.size]
    }

    private fun px(dp: Int, density: Float): Int = (dp * density).toInt()
}
