package com.nova.browser.catalog

/**
 * One channel's broadcast file (`catalog/channels/<id>.json`): the programmes of its day.
 *
 * Separate from the lineup on purpose — this is the file a schedule editor rewrites, and only
 * this channel's viewers see the change. Each programme names the second of day it starts and how
 * long it runs; the player derives the "live" position from the wall clock, so nothing is seekable.
 */
data class ChannelSlot(
    /** The programme's name, part of the schedule the file carries. */
    val title: String,
    /** Second of day the clip starts, 0..86399. Whole minutes are enough for a hand-written
     *  schedule, but back-to-back episodes that each run 23-24 minutes do not land on minute
     *  boundaries, and a minute-resolution start would either cut the tail or replay the head. */
    val startSecond: Int,
    /** How long the clip runs, in seconds. */
    val seconds: Int,
    val url: String
) {
    /** The start floored to its minute, for anything that only shows a clock. */
    val startMinute: Int get() = startSecond / 60
}

data class ChannelSchedule(val slots: List<ChannelSlot>)

object ChannelScheduleJson {

    /** A day's file can be long: the Nelly channel carries 30 episodes plus 30 ad breaks (60 entries),
     *  and the old cap of 48 cut the day's last episodes off. 96 leaves room for similar files. */
    private const val MAX_SLOTS = 96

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
            val start = secondsOfDay(o.optString("start")) ?: continue
            val url = o.optString("url").trim()
            if (!url.startsWith("http://", ignoreCase = true) &&
                !url.startsWith("https://", ignoreCase = true)
            ) {
                continue
            }
            val seconds = o.optInt("seconds", 0).takeIf { it > 0 } ?: DEFAULT_SLOT_SECONDS
            slots += ChannelSlot(o.optString("title").trim(), start, seconds, url)
        }
        return if (slots.isEmpty()) null else ChannelSchedule(slots.sortedBy { it.startSecond })
    }

    /** "08:30:15" / "8:30:15" / "08:30" / "8:30" → second of day. Null for anything else. */
    fun secondsOfDay(value: String?): Int? {
        val text = value?.trim().orEmpty()
        if (text.isEmpty()) return null
        val parts = text.split(':')
        if (parts.size < 2 || parts.size > 3) return null
        val hour = parts[0].toIntOrNull() ?: return null
        val minute = parts[1].toIntOrNull() ?: return null
        val second = if (parts.size == 3) (parts[2].toIntOrNull() ?: return null) else 0
        if (hour !in 0..23 || minute !in 0..59 || second !in 0..59) return null
        return hour * 3600 + minute * 60 + second
    }

    /** The minute of day a start names, for callers that only care about whole minutes. */
    fun minutesOf(value: String?): Int? = secondsOfDay(value)?.div(60)

    /** The schedule as the file's own shape, for the disk cache (second back to "HH:mm:ss"). */
    fun toJson(schedule: ChannelSchedule): String = buildString {
        append("{\"version\":1,\"programs\":[")
        schedule.slots.forEachIndexed { i, slot ->
            if (i > 0) append(',')
            append("{\"title\":\"").append(esc(slot.title))
            append("\",\"start\":\"").append(hhmmss(slot.startSecond))
            append("\",\"seconds\":").append(slot.seconds)
            append(",\"url\":\"").append(esc(slot.url)).append("\"}")
        }
        append("]}")
    }

    private fun hhmmss(second: Int): String {
        val s = ((second % 86400) + 86400) % 86400
        fun two(v: Int) = v.toString().padStart(2, '0')
        return two(s / 3600) + ":" + two((s % 3600) / 60) + ":" + two(s % 60)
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
