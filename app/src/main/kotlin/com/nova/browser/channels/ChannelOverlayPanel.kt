package com.nova.browser.channels

import android.content.Context
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.nova.browser.R

/**
 * The channel's on-screen settings, driven by the remote: one row per choice, LEFT/RIGHT steps a
 * value, OK steps it forward, BACK closes. It exists so colours, font, size and position can be
 * fixed on the TV itself — no rebuild and no GitHub edit — while the channel keeps playing.
 *
 * The panel owns no state: every step is handed back through [onChanged] with the complete
 * [OverlaySettings], which the activity persists and applies to the ticker and the clock at once.
 */
class ChannelOverlayPanel(context: Context) : FrameLayout(context) {

    private val rows: LinearLayout
    private val title: TextView
    private val hint: TextView

    private var settings = OverlaySettings()
    private var values = emptyList<() -> Unit>()
    private var onChanged: (OverlaySettings) -> Unit = {}
    private var onEditLogo: () -> Unit = {}
    private var onClose: () -> Unit = {}

    init {
        LayoutInflater.from(context).inflate(R.layout.channel_overlay_panel, this, true)
        rows = findViewById(R.id.overlayRows)
        title = findViewById(R.id.overlayTitle)
        hint = findViewById(R.id.overlayHint)
        visibility = View.GONE
    }

    fun isOpen(): Boolean = visibility == View.VISIBLE

    fun bind(
        onChanged: (OverlaySettings) -> Unit,
        onEditLogo: () -> Unit,
        onClose: () -> Unit
    ) {
        this.onChanged = onChanged
        this.onEditLogo = onEditLogo
        this.onClose = onClose
    }

    fun show(current: OverlaySettings, channelName: String) {
        settings = current
        title.text = context.getString(R.string.overlay_title, channelName)
        hint.text = context.getString(R.string.overlay_hint)
        buildRows()
        visibility = View.VISIBLE
        post { restoreFocus() }
    }

    fun close() {
        visibility = View.GONE
    }

    fun restoreFocus(): Boolean {
        val first = (2 until rows.childCount).map(rows::getChildAt).firstOrNull { it.isFocusable } ?: return false
        return first.requestFocus()
    }

    // ------------------------------------------------------------------ rows

    private fun buildRows() {
        while (rows.childCount > 2) rows.removeViewAt(2)
        values = emptyList()
        val updaters = ArrayList<() -> Unit>()

        fun row(label: String, value: () -> String, step: (Int) -> Unit) {
            val v = LayoutInflater.from(context).inflate(R.layout.channel_overlay_row, rows, false)
            v.findViewById<TextView>(R.id.overlayRowLabel).text = label
            val valueView = v.findViewById<TextView>(R.id.overlayRowValue)
            val update = { valueView.text = value() }
            update()
            updaters += update
            v.setOnKeyListener { _, code, event ->
                if (event.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
                when (code) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> { step(-1); updaters.forEach { it() }; true }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> { step(1); updaters.forEach { it() }; true }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        step(1); updaters.forEach { it() }; true
                    }
                    else -> false
                }
            }
            v.setOnClickListener { step(1); updaters.forEach { it() } }
            rows.addView(v)
        }

        // A section label, like the settings screen's.
        val section = TextView(context).apply {
            text = context.getString(R.string.overlay_section_screen)
            setTextColor(context.getColor(R.color.text_dim))
            textSize = 12f
            letterSpacing = 0.14f
            setPadding(4, 6, 4, 8)
            isFocusable = false
        }
        rows.addView(section)
        row(context.getString(R.string.dim_row), { "${settings.dimPercent}%" }) { d ->
            settings = settings.copy(
                dimPercent = (settings.dimPercent + OverlaySettings.DIM_STEP * d)
                    .coerceIn(0, OverlaySettings.MAX_DIM_PERCENT)
            ); push()
        }

        rows.addView(TextView(context).apply {
            text = context.getString(R.string.overlay_section_ticker)
            setTextColor(context.getColor(R.color.text_dim))
            textSize = 12f
            letterSpacing = 0.14f
            setPadding(4, 14, 4, 8)
            isFocusable = false
        })

        row(context.getString(R.string.overlay_ticker_on), { onOff(settings.tickerOn) }) { d ->
            settings = settings.copy(tickerOn = otherClock(settings.tickerOn, d)); push()
        }
        row(context.getString(R.string.overlay_mode), { modeName(settings.mode) }) { d ->
            settings = settings.copy(mode = otherMode(settings.mode, d)); push()
        }
        row(context.getString(R.string.overlay_font), { fontName(settings.font) }) { d ->
            settings = settings.copy(font = other(settings.font, d)); push()
        }
        row(context.getString(R.string.overlay_bg), { colorName(settings.bgColor, OverlaySettings.BG_COLORS, false) }) { d ->
            settings = settings.copy(bgColor = cycleColor(OverlaySettings.BG_COLORS, settings.bgColor, d)); push()
        }
        row(context.getString(R.string.overlay_fg), { colorName(settings.textColor, OverlaySettings.TEXT_COLORS, true) }) { d ->
            settings = settings.copy(textColor = cycleColor(OverlaySettings.TEXT_COLORS, settings.textColor, d)); push()
        }
        row(context.getString(R.string.overlay_opacity), { "${settings.bgOpacity} %" }) { d ->
            settings = settings.copy(bgOpacity = (settings.bgOpacity - 10 * d).coerceIn(0, 100)); push()
        }
        row(context.getString(R.string.overlay_text_size), { "${settings.textSizeSp}" }) { d ->
            settings = settings.copy(
                textSizeSp = (settings.textSizeSp + d)
                    .coerceIn(TickerLayout.MIN_TEXT_SP, TickerLayout.MAX_TEXT_SP)
            ); push()
        }
        row(context.getString(R.string.overlay_height), { "${settings.heightDp}" }) { d ->
            settings = settings.copy(
                heightDp = (settings.heightDp + 2 * d)
                    .coerceIn(TickerLayout.MIN_HEIGHT_DP, TickerLayout.MAX_HEIGHT_DP)
            ); push()
        }
        row(context.getString(R.string.overlay_bottom), { "${settings.bottomDp}" }) { d ->
            settings = settings.copy(bottomDp = (settings.bottomDp + 4 * d).coerceIn(0, TickerLayout.MAX_MARGIN_DP)); push()
        }
        row(context.getString(R.string.overlay_right), { "${settings.rightDp}" }) { d ->
            settings = settings.copy(rightDp = (settings.rightDp + 4 * d).coerceIn(0, TickerLayout.MAX_MARGIN_DP)); push()
        }
        row(context.getString(R.string.overlay_left), { "${settings.leftDp}" }) { d ->
            settings = settings.copy(leftDp = (settings.leftDp + 4 * d).coerceIn(0, TickerLayout.MAX_MARGIN_DP)); push()
        }
        row(context.getString(R.string.overlay_speed), { "${settings.speedDp}" }) { d ->
            settings = settings.copy(
                speedDp = (settings.speedDp + 10 * d)
                    .coerceIn(TickerLayout.MIN_SPEED_DP, TickerLayout.MAX_SPEED_DP)
            ); push()
        }
        row(context.getString(R.string.overlay_hold), { context.getString(R.string.overlay_seconds, settings.holdSeconds) }) { d ->
            settings = settings.copy(
                holdSeconds = (settings.holdSeconds + d)
                    .coerceIn(TickerLayout.MIN_HOLD_S, TickerLayout.MAX_HOLD_S)
            ); push()
        }

        rows.addView(TextView(context).apply {
            text = context.getString(R.string.overlay_section_clock)
            setTextColor(context.getColor(R.color.text_dim))
            textSize = 12f
            letterSpacing = 0.14f
            setPadding(4, 14, 4, 8)
            isFocusable = false
        })
        row(context.getString(R.string.overlay_clock), { clockName(settings.clockOverride) }) { d ->
            settings = settings.copy(clockOverride = otherClock(settings.clockOverride, d)); push()
        }
        row(context.getString(R.string.overlay_clock_anchor), { anchorName(settings.clockAnchor) }) { d ->
            settings = settings.copy(clockAnchor = ClockPlacement.next(settings.clockAnchor, d)); push()
        }
        row(context.getString(R.string.overlay_clock_font), { fontName(settings.clockFont) }) { d ->
            settings = settings.copy(clockFont = other(settings.clockFont, d)); push()
        }
        row(context.getString(R.string.overlay_clock_size), { "${settings.clockSizeSp}" }) { d ->
            settings = settings.copy(clockSizeSp = (settings.clockSizeSp + 2 * d).coerceIn(12, 40)); push()
        }

        // The logo keeps its own ruler (MENU used to open it directly); this row hands over.
        row(context.getString(R.string.overlay_logo_position), { context.getString(R.string.overlay_logo_open) }) {
            onEditLogo()
        }

        values = updaters
    }

    private fun push() {
        // The first press makes these the viewer's own: from here on the channel's file cannot
        // restyle the bar under them.
        settings = settings.copy(custom = true)
        values.forEach { it() }
        onChanged(settings)
    }

    // ---------------------------------------------------------------- labels

    private fun onOff(on: Boolean?) = context.getString(
        when (on) {
            true -> R.string.overlay_on
            false -> R.string.overlay_off
            null -> R.string.overlay_clock_channel
        }
    )

    private fun modeName(mode: TickerMode?) = context.getString(
        when (mode) {
            TickerMode.MARQUEE -> R.string.overlay_mode_marquee
            TickerMode.CARD -> R.string.overlay_mode_card
            null -> R.string.overlay_clock_channel
        }
    )

    private fun fontName(font: TickerFont) = context.getString(
        if (font == TickerFont.THMANYAH) R.string.overlay_font_thmanyah else R.string.overlay_font_system
    )

    private fun anchorName(anchor: ClockAnchor) = context.getString(
        when (anchor) {
            ClockAnchor.BOTTOM_LEFT -> R.string.overlay_clock_anchor_bottom_left
            ClockAnchor.BOTTOM_RIGHT -> R.string.overlay_clock_anchor_bottom_right
            ClockAnchor.TOP_LEFT -> R.string.overlay_clock_anchor_top_left
            ClockAnchor.TOP_RIGHT -> R.string.overlay_clock_anchor_top_right
        }
    )

    private fun clockName(value: Boolean?) = context.getString(
        when (value) {
            true -> R.string.overlay_clock_on
            false -> R.string.overlay_clock_off
            null -> R.string.overlay_clock_channel
        }
    )

    private fun colorName(color: Int?, palette: List<Int>, text: Boolean): String {
        if (color == null) return context.getString(R.string.overlay_clock_channel)
        val i = palette.indexOf(color)
        if (i < 0) return context.getString(R.string.overlay_color_custom)
        val names = if (text) TEXT_NAMES else BG_NAMES
        return context.getString(names[i.coerceIn(0, names.lastIndex)])
    }

    /** null (= the channel's colour) is the first stop of every colour row. */
    private fun cycleColor(palette: List<Int>, current: Int?, d: Int): Int? {
        val order: List<Int?> = listOf(null) + palette
        val i = order.indexOf(current).let { if (it < 0) 0 else it }
        return order[((i + d) % order.size + order.size) % order.size]
    }

    private fun otherMode(mode: TickerMode?, d: Int): TickerMode? {
        val order = listOf(null, TickerMode.MARQUEE, TickerMode.CARD)
        val i = order.indexOf(mode).let { if (it < 0) 0 else it }
        return order[((i + d) % order.size + order.size) % order.size]
    }

    private fun other(font: TickerFont, d: Int): TickerFont =
        if (d == 0) font else if (font == TickerFont.THMANYAH) TickerFont.SYSTEM else TickerFont.THMANYAH

    private fun otherClock(value: Boolean?, d: Int): Boolean? {
        val order = listOf(null, true, false)
        val i = order.indexOf(value).let { if (it < 0) 0 else it }
        return order[((i + d) % order.size + order.size) % order.size]
    }

    private fun cycle(palette: List<Int>, current: Int, d: Int): Int {
        val i = palette.indexOf(current).let { if (it < 0) 0 else it }
        return palette[((i + d) % palette.size + palette.size) % palette.size]
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_DOWN) {
            onClose()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private companion object {
        val BG_NAMES = intArrayOf(
            R.string.overlay_bg_night, R.string.overlay_bg_red, R.string.overlay_bg_blue,
            R.string.overlay_bg_green, R.string.overlay_bg_purple, R.string.overlay_bg_grey
        )
        val TEXT_NAMES = intArrayOf(
            R.string.overlay_fg_white, R.string.overlay_fg_gold, R.string.overlay_fg_yellow,
            R.string.overlay_fg_mint, R.string.overlay_fg_cyan, R.string.overlay_fg_black
        )
    }
}
