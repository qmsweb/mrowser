package com.nova.browser.channels

import android.content.Context

/**
 * The viewer's overlay choices, stored whole in one private `SharedPreferences` file — the same
 * shape as the channel logo ruler, which keeps its distance per channel in `channel_logo_v2`.
 *
 * Everything is optional on disk: a missing key keeps the default, so an older install's file
 * (or a half-written one) still loads.
 */
object OverlayPrefs {

    private const val FILE = "channel_overlay_v1"

    /** Stored value for "no choice": the channel's suggestion applies. */
    private const val NONE = Int.MIN_VALUE

    fun load(context: Context): OverlaySettings {
        val p = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val d = OverlaySettings()
        return OverlaySettings(
            tickerOn = when (p.getInt("ticker_on", -1)) { 0 -> false; 1 -> true; else -> null },
            mode = when (val m = p.getString("ticker_mode", null)) {
                TickerMode.MARQUEE.name -> TickerMode.MARQUEE
                TickerMode.CARD.name -> TickerMode.CARD
                else -> null
            },
            font = enumOf(p.getString("ticker_font", null), d.font),
            bgColor = p.getInt("ticker_bg", NONE).takeIf { it != NONE },
            textColor = p.getInt("ticker_fg", NONE).takeIf { it != NONE },
            textSizeSp = p.getInt("ticker_text_sp", d.textSizeSp)
                .coerceIn(TickerLayout.MIN_TEXT_SP, TickerLayout.MAX_TEXT_SP),
            heightDp = p.getInt("ticker_height", d.heightDp)
                .coerceIn(TickerLayout.MIN_HEIGHT_DP, TickerLayout.MAX_HEIGHT_DP),
            bottomDp = p.getInt("ticker_bottom", d.bottomDp).coerceIn(0, TickerLayout.MAX_MARGIN_DP),
            leftDp = p.getInt("ticker_left", d.leftDp).coerceIn(0, TickerLayout.MAX_MARGIN_DP),
            rightDp = p.getInt("ticker_right", d.rightDp).coerceIn(0, TickerLayout.MAX_MARGIN_DP),
            speedDp = p.getInt("ticker_speed", d.speedDp)
                .coerceIn(TickerLayout.MIN_SPEED_DP, TickerLayout.MAX_SPEED_DP),
            holdSeconds = p.getInt("ticker_hold", d.holdSeconds)
                .coerceIn(TickerLayout.MIN_HOLD_S, TickerLayout.MAX_HOLD_S),
            clockOverride = when (val v = p.getInt("clock_override", -1)) {
                0 -> false
                1 -> true
                else -> null
            },
            clockFont = enumOf(p.getString("clock_font", null), d.clockFont),
            clockSizeSp = p.getInt("clock_text_sp", d.clockSizeSp).coerceIn(12, 40),
            clockAnchor = enumOf(p.getString("clock_anchor", null), d.clockAnchor),
            bgOpacity = p.getInt("ticker_bg_op", d.bgOpacity).coerceIn(0, 100),
            dimPercent = p.getInt("dim_percent", d.dimPercent)
                .coerceIn(0, OverlaySettings.MAX_DIM_PERCENT),
            custom = p.getBoolean("custom", false)
        )
    }

    fun save(context: Context, s: OverlaySettings) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putInt("ticker_on", when (s.tickerOn) { false -> 0; true -> 1; null -> -1 })
            .putString("ticker_mode", s.mode?.name)
            .putString("ticker_font", s.font.name)
            .putInt("ticker_bg", s.bgColor ?: NONE)
            .putInt("ticker_fg", s.textColor ?: NONE)
            .putInt("ticker_text_sp", s.textSizeSp)
            .putInt("ticker_height", s.heightDp)
            .putInt("ticker_bottom", s.bottomDp)
            .putInt("ticker_left", s.leftDp)
            .putInt("ticker_right", s.rightDp)
            .putInt("ticker_speed", s.speedDp)
            .putInt("ticker_hold", s.holdSeconds)
            .putInt("clock_override", when (s.clockOverride) { false -> 0; true -> 1; null -> -1 })
            .putString("clock_font", s.clockFont.name)
            .putInt("clock_text_sp", s.clockSizeSp)
            .putString("clock_anchor", s.clockAnchor.name)
            .putInt("ticker_bg_op", s.bgOpacity)
            .putInt("dim_percent", s.dimPercent.coerceIn(0, OverlaySettings.MAX_DIM_PERCENT))
            .putBoolean("custom", s.custom)
            .apply()
    }

    private inline fun <reified T : Enum<T>> enumOf(name: String?, fallback: T): T =
        if (name == null) fallback else enumValues<T>().firstOrNull { it.name == name } ?: fallback
}
