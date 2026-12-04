package com.nova.browser.catalog

/**
 * The mock channel lineup, read from the project's GitHub folder (`catalog/channels.json`).
 *
 * A channel is a name, a logo URL and a daily programme: an ordered list of clips, each with the
 * minute of day it starts (the player derives its "live" position from the wall clock, so there is
 * nothing to seek) and how long the clip runs. Pure parsing only — the fetch and the cache live in
 * [ChannelRepository], and the clock arithmetic in [ChannelLive].
 */
data class Channel(
    val id: String,
    val name: String,
    val logo: String,
    val slots: List<ChannelSlot>
)

data class ChannelSlot(
    /** The programme's name, shown nowhere yet but part of the schedule the file carries. */
    val title: String,
    /** Minute of day the clip starts, 0..1439. */
    val startMinute: Int,
    /** How long the clip runs, in seconds. */
    val seconds: Int,
    val url: String
)

data class ChannelCatalog(val channels: List<Channel>)

object ChannelJson {

    private const val MAX_CHANNELS = 40
    private const val MAX_SLOTS = 48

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
            val slots = parseSlots(o.optJSONArray("schedule"))
            if (slots.isEmpty()) continue
            channels += Channel(id, name, o.optString("logo").trim(), slots)
        }
        return ChannelCatalog(channels)
    }

    private fun parseSlots(array: org.json.JSONArray?): List<ChannelSlot> {
        if (array == null) return emptyList()
        val slots = ArrayList<ChannelSlot>()
        for (i in 0 until minOf(array.length(), MAX_SLOTS)) {
            val o = array.optJSONObject(i) ?: continue
            val start = minutesOf(o.optString("start")) ?: continue
            val url = o.optString("url").trim()
            if (!url.startsWith("http://", ignoreCase = true) &&
                !url.startsWith("https://", ignoreCase = true)
            ) {
                continue
            }
            val seconds = o.optInt("seconds", 0).takeIf { it > 0 } ?: DEFAULT_SLOT_SECONDS
            slots += ChannelSlot(o.optString("title").trim(), start, seconds, url)
        }
        return slots.sortedBy { it.startMinute }
    }

    /** "08:30" / "8:30" / "08:30:00" → 510. Null for anything else. */
    fun minutesOf(value: String?): Int? {
        val text = value?.trim().orEmpty()
        if (text.isEmpty()) return null
        val parts = text.split(':')
        if (parts.size < 2) return null
        val hour = parts[0].toIntOrNull() ?: return null
        val minute = parts[1].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour * 60 + minute
    }

    /** The lineup as the file's own shape, for the disk cache (minute back to "HH:mm"). */
    fun toJson(catalog: ChannelCatalog): String = buildString {
        append("{\"version\":1,\"channels\":[")
        catalog.channels.forEachIndexed { c, channel ->
            if (c > 0) append(',')
            append("{\"id\":\"").append(esc(channel.id))
            append("\",\"name\":\"").append(esc(channel.name))
            append("\",\"logo\":\"").append(esc(channel.logo))
            append("\",\"schedule\":[")
            channel.slots.forEachIndexed { s, slot ->
                if (s > 0) append(',')
                append("{\"title\":\"").append(esc(slot.title))
                append("\",\"start\":\"").append(hhmm(slot.startMinute))
                append("\",\"seconds\":").append(slot.seconds)
                append(",\"url\":\"").append(esc(slot.url)).append("\"}")
            }
            append("]}")
        }
        append("]}")
    }

    private fun hhmm(minute: Int): String {
        val m = ((minute % 1440) + 1440) % 1440
        return (m / 60).toString().padStart(2, '0') + ":" + (m % 60).toString().padStart(2, '0')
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

    const val DEFAULT_SLOT_SECONDS = 1800
}
