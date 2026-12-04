package com.nova.browser.catalog

import com.nova.browser.channels.TickerMode

/**
 * What a channel's lineup entry says about its news ticker: whether it starts on, which mode, and
 * where the headlines come from. Pure parsing; the look (colours, font, size, position) belongs to
 * the viewer's own settings in [com.nova.browser.channels.OverlaySettings].
 *
 * ```json
 * "ticker": {
 *   "enabled": true,
 *   "mode": "marquee",              // or "card"
 *   "items": ["عاجل …", "…"],        // shown before/without a feed
 *   "feed": "https://…/rss.xml"      // optional: its headlines replace items
 * }
 * ```
 */
data class TickerSpec(
    val enabled: Boolean = false,
    val mode: TickerMode? = null,
    val items: List<String> = emptyList(),
    val feed: String? = null,
    /** Merge the channel's own programme guide into the cards ("الآن" / "التالي" …). */
    val scheduleCards: Boolean = false,
    /** The channel's suggested bar colour; the viewer's own choice wins when set. */
    val bgColor: Int? = null,
    /** The channel's suggested text colour, as above. */
    val textColor: Int? = null,
    /** The channel's suggested look, all optional: an edit here restyles the bar with no update. */
    val font: com.nova.browser.channels.TickerFont? = null,
    val textSizeSp: Int? = null,
    val heightDp: Int? = null,
    val bottomDp: Int? = null,
    val leftDp: Int? = null,
    val rightDp: Int? = null,
    val speedDp: Int? = null,
    val holdSeconds: Int? = null
)

object TickerJson {

    private const val MAX_ITEMS = 30
    private const val MAX_ITEM_CHARS = 300

    fun parse(value: Any?): TickerSpec? {
        val o = value as? org.json.JSONObject ?: return null
        val items = ArrayList<String>()
        val array = o.optJSONArray("items")
        if (array != null) {
            for (i in 0 until minOf(array.length(), MAX_ITEMS)) {
                val text = array.optString(i).trim()
                if (text.isNotEmpty()) items += text.take(MAX_ITEM_CHARS)
            }
        }
        val feed = o.optString("feed").trim()
            .takeIf { it.startsWith("http://") || it.startsWith("https://") }
        val mode = when (o.optString("mode").trim().lowercase()) {
            "card", "كارت", "بطاقة" -> TickerMode.CARD
            "marquee", "scroll", "تمرير" -> TickerMode.MARQUEE
            else -> null
        }
        val scheduleCards = o.optBoolean("scheduleCards", false) || o.optBoolean("schedule_cards", false)
        val bg = colorOf(o.optString("bg").ifBlank { o.optString("background") })
        val fg = colorOf(o.optString("fg").ifBlank { o.optString("text") })
        val font = when (o.optString("font").trim().lowercase()) {
            "thmanyah", "ثمانية" -> com.nova.browser.channels.TickerFont.THMANYAH
            "system", "النظام" -> com.nova.browser.channels.TickerFont.SYSTEM
            else -> null
        }
        fun number(key: String, min: Int, max: Int): Int? =
            o.optInt(key, Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE }?.coerceIn(min, max)
        // A ticker with nothing to say is not a ticker.
        if (items.isEmpty() && feed == null && !scheduleCards) return null
        return TickerSpec(
            enabled = o.optBoolean("enabled", false),
            mode = mode,
            items = items,
            feed = feed,
            scheduleCards = scheduleCards,
            bgColor = bg,
            textColor = fg,
            font = font,
            textSizeSp = number("textSize", 10, 48),
            heightDp = number("height", 24, 240),
            bottomDp = number("bottom", 0, 600),
            leftDp = number("left", 0, 600),
            rightDp = number("right", 0, 600),
            speedDp = number("speed", 20, 400),
            holdSeconds = number("hold", 2, 60)
        )
    }

    fun toJson(spec: TickerSpec?): String {
        if (spec == null) return "null"
        val parts = ArrayList<String>()
        parts += "\"enabled\":" + spec.enabled
        spec.mode?.let {
            parts += "\"mode\":\"" + when (it) {
                TickerMode.MARQUEE -> "marquee"
                TickerMode.CARD -> "card"
            } + "\""
        }
        if (spec.items.isNotEmpty()) {
            parts += "\"items\":[" + spec.items.joinToString(",") { "\"" + esc(it) + "\"" } + "]"
        }
        spec.feed?.let { parts += "\"feed\":\"" + esc(it) + "\"" }
        if (spec.scheduleCards) parts += "\"scheduleCards\":true"
        spec.bgColor?.let { parts += "\"bg\":\"#" + String.format("%06X", it and 0xFFFFFF) + "\"" }
        spec.textColor?.let { parts += "\"fg\":\"#" + String.format("%06X", it and 0xFFFFFF) + "\"" }
        spec.font?.let {
            parts += "\"font\":\"" + when (it) {
                com.nova.browser.channels.TickerFont.THMANYAH -> "thmanyah"
                com.nova.browser.channels.TickerFont.SYSTEM -> "system"
            } + "\""
        }
        spec.textSizeSp?.let { parts += "\"textSize\":" + it }
        spec.heightDp?.let { parts += "\"height\":" + it }
        spec.bottomDp?.let { parts += "\"bottom\":" + it }
        spec.leftDp?.let { parts += "\"left\":" + it }
        spec.rightDp?.let { parts += "\"right\":" + it }
        spec.speedDp?.let { parts += "\"speed\":" + it }
        spec.holdSeconds?.let { parts += "\"hold\":" + it }
        return "{" + parts.joinToString(",") + "}"
    }

    /** "#RRGGBB" or "#AARRGGBB" → ARGB int; anything else is no colour at all. */
    fun colorOf(value: String?): Int? {
        val hex = value?.trim()?.removePrefix("#") ?: return null
        return when (hex.length) {
            6 -> ("FF" + hex).toLongOrNull(16)?.toInt()
            8 -> hex.toLongOrNull(16)?.toInt()
            else -> null
        }
    }

    private fun esc(value: String): String = buildString(value.length) {
        value.forEach { c ->
            when (c) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(c)
            }
        }
    }
}
