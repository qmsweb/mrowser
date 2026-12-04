package com.nova.browser.catalog

/**
 * One channel's broadcast file (`catalog/channels/<id>.json`): the programmes of its day.
 *
 * Separate from the lineup on purpose — this is the file a schedule editor rewrites, and only
 * this channel's viewers see the change. Each programme names the minute of day it starts and how
 * long it runs; the player derives the "live" position from the wall clock, so nothing is seekable.
 */
data class ChannelSlot(
    /** The programme's name, part of the schedule the file carries. */
    val title: String,
    /** Minute of day the clip starts, 0..1439. */
    val startMinute: Int,
    /** How long the clip runs, in seconds. */
    val seconds: Int,
    val url: String
)

data class ChannelSchedule(val slots: List<ChannelSlot>)

object ChannelScheduleJson {

    private const val MAX_SLOTS = 48

    /** Null when the document is not a schedule; unplayable programmes are skipped one by one. */
    fun parse(text: String): ChannelSchedule? {
        val root = try {
            org.json.JSONObject(text)
        } catch (e: Exception) {
            return null
        }
        val array = root.optJSONArray("programs") ?: root.optJSONArray("schedule") ?: return null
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
        return if (slots.isEmpty()) null else ChannelSchedule(slots.sortedBy { it.startMinute })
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

    /** The schedule as the file's own shape, for the disk cache (minute back to "HH:mm"). */
    fun toJson(schedule: ChannelSchedule): String = buildString {
        append("{\"version\":1,\"programs\":[")
        schedule.slots.forEachIndexed { i, slot ->
            if (i > 0) append(',')
            append("{\"title\":\"").append(esc(slot.title))
            append("\",\"start\":\"").append(hhmm(slot.startMinute))
            append("\",\"seconds\":").append(slot.seconds)
            append(",\"url\":\"").append(esc(slot.url)).append("\"}")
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
