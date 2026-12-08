package com.nova.browser.channels

/**
 * Everything the news ticker's look and behaviour is made of, in one value — and the pure
 * arithmetic that turns it into pixels and into "which headline is due now". No Android imports:
 * the view and the channel activity apply these numbers, so every clamp is unit-tested.
 */

enum class TickerMode { MARQUEE, CARD }

enum class TickerFont { THMANYAH, SYSTEM }

/**
 * The viewer's own choices for the channel overlays. Persisted as a whole (see [OverlayPrefs]);
 * the channel's file only decides what the news *is* and, as a default, whether it starts on.
 */
data class OverlaySettings(
    /** null = the channel's file decides; true/false are the viewer's own choice. */
    val tickerOn: Boolean? = null,
    /** null = the channel's file decides, else [TickerMode.MARQUEE]. */
    val mode: TickerMode? = null,
    val font: TickerFont = TickerFont.THMANYAH,
    /** ARGB; null = the channel's own suggestion, else [DEFAULT_BG]. */
    val bgColor: Int? = null,
    /** ARGB; null = the channel's own suggestion, else [DEFAULT_TEXT]. */
    val textColor: Int? = null,
    val textSizeSp: Int = 20,
    val heightDp: Int = 52,
    val bottomDp: Int = 28,
    val leftDp: Int = 48,
    val rightDp: Int = 48,
    /** Marquee speed in dp per second. */
    val speedDp: Int = 90,
    /** How long one headline stays in card mode, in seconds. */
    val holdSeconds: Int = 6,
    /** null = the channel's own switch decides; true/false override it. */
    val clockOverride: Boolean? = null,
    val clockFont: TickerFont = TickerFont.THMANYAH,
    val clockSizeSp: Int = 20,
    /** The screen corner the clock sits in; the channel file has no opinion on it. */
    val clockAnchor: ClockAnchor = ClockAnchor.BOTTOM_LEFT,
    /** The bar's own opacity in percent; 100 keeps whatever alpha the colour carries. */
    val bgOpacity: Int = 100,
    /** Screen dimming, 0..[MAX_DIM_PERCENT]: the channel keeps its own level. */
    val dimPercent: Int = 0,
    /**
     * true once the viewer changed something here. Until then the channel's file owns the look,
     * so a channel can be re-styled from GitHub without shipping an app update — and the first
     * press in the panel starts from exactly what is on screen.
     */
    val custom: Boolean = false
) {
    companion object {
        val DEFAULT_BG = 0xE60B0F19.toInt()
        val DEFAULT_TEXT = 0xFFFFFFFF.toInt()
        const val MAX_DIM_PERCENT = 90
        const val DIM_STEP = 5

        /** The colours the panel cycles through; the first is the default. */
        val BG_COLORS = listOf(
            0xE60B0F19.toInt(), // ليل
            0xE6B00020.toInt(), // أحمر
            0xE6102A43.toInt(), // أزرق
            0xE60E3D2F.toInt(), // أخضر
            0xE64A148C.toInt(), // بنفسجي
            0xE6E0E0E0.toInt()  // رمادي فاتح
        )

        val TEXT_COLORS = listOf(
            0xFFFFFFFF.toInt(), // أبيض
            0xFFFFD54F.toInt(), // ذهبي
            0xFFFFEB3B.toInt(), // أصفر
            0xFF69F0AE.toInt(), // أخضر فاتح
            0xFF18FFFF.toInt(), // سماوي
            0xFF101010.toInt()  // أسود
        )
    }
}

/**
 * The look actually drawn: the channel's file first, the viewer's own choices over it once they
 * have made any. Pure, so "what will the bar look like" is testable without a device.
 */
object TickerLook {

    data class Look(
        val bgColor: Int,
        val textColor: Int,
        val font: TickerFont,
        val textSizeSp: Int,
        val heightDp: Int,
        val bottomDp: Int,
        val leftDp: Int,
        val rightDp: Int,
        val speedDp: Int,
        val holdSeconds: Int
    )

    fun resolve(settings: OverlaySettings, spec: com.nova.browser.catalog.TickerSpec?): Look {
        val s = seed(settings, spec)
        return Look(
            bgColor = opaque(s.bgColor ?: OverlaySettings.DEFAULT_BG, s.bgOpacity),
            textColor = s.textColor ?: OverlaySettings.DEFAULT_TEXT,
            font = s.font,
            textSizeSp = s.textSizeSp.coerceIn(TickerLayout.MIN_TEXT_SP, TickerLayout.MAX_TEXT_SP),
            heightDp = s.heightDp.coerceIn(TickerLayout.MIN_HEIGHT_DP, TickerLayout.MAX_HEIGHT_DP),
            bottomDp = s.bottomDp.coerceIn(0, TickerLayout.MAX_MARGIN_DP),
            leftDp = s.leftDp.coerceIn(0, TickerLayout.MAX_MARGIN_DP),
            rightDp = s.rightDp.coerceIn(0, TickerLayout.MAX_MARGIN_DP),
            speedDp = s.speedDp.coerceIn(TickerLayout.MIN_SPEED_DP, TickerLayout.MAX_SPEED_DP),
            holdSeconds = s.holdSeconds.coerceIn(TickerLayout.MIN_HOLD_S, TickerLayout.MAX_HOLD_S)
        )
    }

    /**
     * The settings a panel should open on: the viewer's own if they have any, else the channel's
     * values folded over the app's defaults — so the first press saves what is already drawn.
     */
    fun seed(settings: OverlaySettings, spec: com.nova.browser.catalog.TickerSpec?): OverlaySettings {
        if (settings.custom || spec == null) return settings
        return settings.copy(
            font = spec.font ?: settings.font,
            bgColor = settings.bgColor ?: spec.bgColor,
            textColor = settings.textColor ?: spec.textColor,
            textSizeSp = spec.textSizeSp ?: settings.textSizeSp,
            heightDp = spec.heightDp ?: settings.heightDp,
            bottomDp = spec.bottomDp ?: settings.bottomDp,
            leftDp = spec.leftDp ?: settings.leftDp,
            rightDp = spec.rightDp ?: settings.rightDp,
            speedDp = spec.speedDp ?: settings.speedDp,
            holdSeconds = spec.holdSeconds ?: settings.holdSeconds,
            // The channel file has no opinion on brightness; keep the viewer's own level.
            dimPercent = settings.dimPercent
        )
    }

    /** 100% keeps the colour's own alpha (palette colours carry one); below it is the bar's. */
    fun opaque(color: Int, percent: Int): Int {
        val p = percent.coerceIn(0, 100)
        if (p >= 100) return color
        val a = 255 * p / 100
        return (color and 0x00FFFFFF) or (a shl 24)
    }
}

/** dp → px with the clamps a typo cannot jump over, and the bar always on screen. */
object TickerLayout {

    const val MIN_HEIGHT_DP = 32
    const val MAX_HEIGHT_DP = 200
    const val MAX_MARGIN_DP = 600
    const val MIN_TEXT_SP = 12
    const val MAX_TEXT_SP = 40
    const val MIN_SPEED_DP = 30
    const val MAX_SPEED_DP = 300
    const val MIN_HOLD_S = 2
    const val MAX_HOLD_S = 30

    /** The narrowest the bar may get, so two large side margins cannot squeeze it off screen. */
    const val MIN_BAR_FRACTION = 0.3f

    data class Insets(val leftPx: Int, val rightPx: Int, val bottomPx: Int, val heightPx: Int)

    fun resolve(settings: OverlaySettings, density: Float, screenWidthPx: Int): Insets =
        resolve(settings.heightDp, settings.bottomDp, settings.leftDp, settings.rightDp, density, screenWidthPx)

    fun resolve(
        heightDp: Int,
        bottomDp: Int,
        leftDp: Int,
        rightDp: Int,
        density: Float,
        screenWidthPx: Int
    ): Insets {
        val height = px(heightDp.coerceIn(MIN_HEIGHT_DP, MAX_HEIGHT_DP), density)
        val bottom = px(bottomDp.coerceIn(0, MAX_MARGIN_DP), density)
        var left = px(leftDp.coerceIn(0, MAX_MARGIN_DP), density)
        var right = px(rightDp.coerceIn(0, MAX_MARGIN_DP), density)
        if (screenWidthPx > 0) {
            val keep = (screenWidthPx * MIN_BAR_FRACTION).toInt()
            val excess = left + right + keep - screenWidthPx
            if (excess > 0) {
                // Take it off the wider side first: shrinking the smaller one would just move
                // the bar off-centre and then hit zero.
                val fromLeft = minOf(left, excess)
                left -= fromLeft
                val rest = excess - fromLeft
                val fromRight = minOf(right, rest)
                right -= fromRight
                val still = rest - fromRight
                if (still > 0) left = (left - still).coerceAtLeast(0)
            }
        }
        return Insets(left, right, bottom, height)
    }

    private fun px(dp: Int, density: Float): Int = (dp.coerceAtLeast(0) * density).toInt()
}

/** Which headline is on screen at [elapsedMs] of card mode, and how long one stays. */
object TickerSequence {

    fun holdMs(seconds: Int): Long =
        seconds.coerceIn(TickerLayout.MIN_HOLD_S, TickerLayout.MAX_HOLD_S) * 1000L

    /** An index into a list of [count] headlines; 0 when there is nothing to show. */
    fun index(count: Int, elapsedMs: Long, holdMs: Long): Int {
        if (count <= 0) return 0
        if (holdMs <= 0L) return 0
        val step = (elapsedMs.coerceAtLeast(0L) / holdMs) % count
        return step.toInt()
    }
}

/**
 * Turns an RSS 2.0 or Atom document into plain headline strings.
 *
 * These feeds are hand-written XML with CDATA, entities and half a dozen namespaces, so this is a
 * tolerant scan rather than a parser: every `<item>`/`<entry>` block contributes its `<title>`,
 * entities are decoded, markup is dropped and the text is collapsed. A feed this cannot read
 * gives an empty list and the channel keeps whatever it was showing.
 */
object NewsFeed {

    const val MAX_ITEMS = 12

    fun parse(xml: String): List<String> {
        val blocks = Regex("<item[\\s>].*?</item>", RegexOption.DOT_MATCHES_ALL).findAll(xml).map { it.value }
            .ifEmpty { Regex("<entry[\\s>].*?</entry>", RegexOption.DOT_MATCHES_ALL).findAll(xml).map { it.value } }
        val titles = blocks.mapNotNull { block ->
            Regex("<title[^>]*>(.*?)</title>", RegexOption.DOT_MATCHES_ALL).find(block)?.groupValues?.get(1)
                ?.let(::clean)?.takeIf { it.isNotEmpty() }
        }
        return titles.distinct().take(MAX_ITEMS).toList()
    }

    /** CDATA away, tags away, entities decoded, whitespace collapsed. */
    fun clean(raw: String): String {
        var text = raw.trim()
        if (text.startsWith("<![CDATA[")) text = text.removePrefix("<![CDATA[")
        if (text.endsWith("]]>")) text = text.removeSuffix("]]>")
        text = text.replace(Regex("<[^>]+>"), " ")
        text = decodeEntities(text)
        // A title that carried escaped markup (&lt;b&gt;) only becomes real markup after the
        // entities are decoded, so the tags are stripped once more.
        text = text.replace(Regex("<[^>]+>"), " ")
        return text.replace(Regex("\\s+"), " ").trim()
    }

    private fun decodeEntities(text: String): String {
        var out = text
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
        // Numeric references: &#39; and &#x27;
        out = Regex("&#(x?)([0-9a-fA-F]+);").replace(out) { m ->
            val hex = m.groupValues[1].isNotEmpty()
            val code = m.groupValues[2].toIntOrNull(if (hex) 16 else 10)
            if (code == null || code <= 0) m.value else String(Character.toChars(code))
        }
        return out
    }
}
