package com.nova.browser.catalog

/**
 * The channel lineup (`catalog/channels.json`): order, names and logos only.
 *
 * A broadcast is not here. Each channel's schedule — its clips and their start times — lives in
 * its own file, named by [Channel.scheduleUrl], so one channel's day can be rewritten without
 * touching the lineup or anybody else's channel. Pure parsing only: the fetch and the caches live
 * in [ChannelRepository], the clock arithmetic in [ChannelLive], the schedule format in
 * [ChannelScheduleJson].
 */
data class Channel(
    val id: String,
    val name: String,
    val logo: ChannelLogo?,
    /**
     * The artwork the channel wears in the lineup (its "cover"): a poster-shaped image, which the
     * tile prefers over [logo] because a logo written on a transparent background leaves the tile
     * half empty. Null = the tile uses the logo, as it always did.
     */
    val cover: String? = null,
    /** Where this channel's schedule lives: an absolute URL, or a path under the catalog folder. */
    val scheduleUrl: String,
    /** Whether the player shows its clock; the lineup file decides, and defaults to on. */
    val showClock: Boolean = true,
    /**
     * How the picture is scaled to the screen for this channel's clips. Null keeps the player's
     * own default (`fit`): the file only overrides it when it has an opinion.
     */
    val fill: VideoFill? = null,
    /** Whether the player shows the on-air episode's title as a chip; off unless the file asks. */
    val episode: Boolean = false,
    /** The channel's news ticker: what it says, and whether it starts on. Null = no ticker. */
    val ticker: TickerSpec? = null
)

/** Where a channel's logo sits, and what it is: a still image and/or an animated GIF. */
data class ChannelLogo(
    /** The still logo, used on the channel tile and in the player when there is no GIF. */
    val url: String,
    /** An animated GIF (transparent background) the player draws instead of [url]. */
    val animatedUrl: String? = null,
    val anchor: LogoAnchor = LogoAnchor.TOP_RIGHT,
    /** Margins in dp from the named edges; null means "use the default for that edge". */
    val right: Int? = null,
    val left: Int? = null,
    val top: Int? = null,
    val bottom: Int? = null,
    /** Logo width in dp; the height follows the image's own ratio. */
    val size: Int? = null,
    /**
     * false = the logo sits inside the picture (so a pillarboxed broadcast keeps it in the
     * picture); true = it is pinned to the screen's own edges, unaffected by the channel's fill
     * mode — which is what keeps it still when `fill` changes.
     */
    val onScreen: Boolean = false
)

enum class LogoAnchor { TOP_RIGHT, TOP_LEFT, BOTTOM_RIGHT, BOTTOM_LEFT }

data class ChannelCatalog(val channels: List<Channel>)

/**
 * True when two lineup entries paint the same channel: the artwork and scaling the player shows,
 * plus the two overlays the activity can toggle. Programs and the ticker are not part of this
 * comparison, so an edit to either of them never restarts the picture.
 */
fun sameConfig(a: Channel, b: Channel): Boolean =
    a.logo == b.logo &&
        a.cover == b.cover &&
        a.fill == b.fill &&
        a.showClock == b.showClock &&
        a.episode == b.episode

object ChannelJson {

    private const val MAX_CHANNELS = 40

    /** Null when the document is not a channel list at all; bad entries are skipped one by one. */
    fun parse(text: String): ChannelCatalog? {
        val root = try {
            org.json.JSONObject(text)
        } catch (e: Exception) {
            return null
        }
        val array = root.optJSONArray("channels") ?: return null
        val channels = ArrayList<Channel>()
        for (i in 0 until minOf(array.length(), MAX_CHANNELS)) {
            val o = array.optJSONObject(i) ?: continue
            val id = o.optString("id").trim().ifEmpty { "ch${i + 1}" }
            val name = o.optString("name").trim()
            if (name.isEmpty()) continue
            // No schedule reference, no channel: a tile that cannot play is a dead button.
            val schedule = o.optString("schedule").trim()
            if (schedule.isEmpty()) continue
            channels += Channel(
                id = id,
                name = name,
                logo = parseLogo(o.opt("logo")),
                cover = o.optString("cover").trim().ifEmpty { null },
                scheduleUrl = schedule,
                showClock = o.optBoolean("clock", true),
                fill = VideoFill.of(o.optString("fill").ifBlank { o.optString("resize") }),
                episode = o.optBoolean("episode", false),
                ticker = TickerJson.parse(o.opt("ticker"))
            )
        }
        return ChannelCatalog(channels)
    }

    /**
     * "logo" is either a URL string (the first shape this file had) or an object carrying the
     * placement: `{"url": …, "animated": …, "anchor": "topRight", "right": 28, "top": 28, "size": 96}`.
     */
    private fun parseLogo(value: Any?): ChannelLogo? = when (value) {
        is String -> value.trim().takeIf { it.isNotEmpty() }?.let { ChannelLogo(it) }
        is org.json.JSONObject -> {
            val url = value.optString("url").trim()
            val animated = value.optString("animated").trim().ifEmpty { null }
            if (url.isEmpty() && animated == null) {
                null
            } else {
                ChannelLogo(
                    url = url,
                    animatedUrl = animated,
                    anchor = anchorOf(value.optString("anchor")),
                    right = dpOf(value, "right"),
                    left = dpOf(value, "left"),
                    top = dpOf(value, "top"),
                    bottom = dpOf(value, "bottom"),
                    size = dpOf(value, "size"),
                    onScreen = value.optBoolean("onScreen", false) ||
                        value.optBoolean("on_screen", false)
                )
            }
        }
        else -> null
    }

    private fun anchorOf(value: String): LogoAnchor = when (value.trim().lowercase()) {
        "topleft", "top_left" -> LogoAnchor.TOP_LEFT
        "bottomright", "bottom_right" -> LogoAnchor.BOTTOM_RIGHT
        "bottomleft", "bottom_left" -> LogoAnchor.BOTTOM_LEFT
        else -> LogoAnchor.TOP_RIGHT
    }

    /** A margin in dp; anything negative or absurd is ignored rather than drawn off-screen. */
    private fun dpOf(o: org.json.JSONObject, key: String): Int? {
        if (!o.has(key)) return null
        val value = o.optInt(key, -1)
        return if (value in 0..MAX_MARGIN_DP) value else null
    }

    /** The lineup as this file's own shape, for the disk cache. */
    fun toJson(catalog: ChannelCatalog): String = buildString {
        append("{\"version\":2,\"channels\":[")
        catalog.channels.forEachIndexed { c, channel ->
            if (c > 0) append(',')
            append("{\"id\":\"").append(esc(channel.id))
            append("\",\"name\":\"").append(esc(channel.name))
            append("\",\"logo\":").append(logoJson(channel.logo))
            channel.cover?.let { append(",\"cover\":\"").append(esc(it)).append("\"") }
            append(",\"schedule\":\"").append(esc(channel.scheduleUrl)).append("\"")
            if (!channel.showClock) append(",\"clock\":false")
            channel.fill?.let { append(",\"fill\":\"").append(it.key).append("\"") }
            if (channel.episode) append(",\"episode\":true")
            if (channel.ticker != null) append(",\"ticker\":").append(TickerJson.toJson(channel.ticker))
            append("}")
        }
        append("]}")
    }

    private fun logoJson(logo: ChannelLogo?): String {
        if (logo == null) return "\"\""
        val parts = ArrayList<String>()
        if (logo.url.isNotEmpty()) parts += "\"url\":\"" + esc(logo.url) + "\""
        logo.animatedUrl?.let { parts += "\"animated\":\"" + esc(it) + "\"" }
        parts += "\"anchor\":\"" + when (logo.anchor) {
            LogoAnchor.TOP_RIGHT -> "topRight"
            LogoAnchor.TOP_LEFT -> "topLeft"
            LogoAnchor.BOTTOM_RIGHT -> "bottomRight"
            LogoAnchor.BOTTOM_LEFT -> "bottomLeft"
        } + "\""
        logo.right?.let { parts += "\"right\":" + it }
        logo.left?.let { parts += "\"left\":" + it }
        logo.top?.let { parts += "\"top\":" + it }
        logo.bottom?.let { parts += "\"bottom\":" + it }
        if (logo.onScreen) parts += "\"onScreen\":true"
        logo.size?.let { parts += "\"size\":" + it }
        return "{" + parts.joinToString(",") + "}"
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

    /** Anything past this is a typo, not a placement: a 1080p screen is 540dp tall. */
    private const val MAX_MARGIN_DP = 2000
}
