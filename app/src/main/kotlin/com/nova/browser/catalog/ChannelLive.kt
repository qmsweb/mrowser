package com.nova.browser.catalog

/**
 * The simulated broadcast position of one channel: which clip is on air now and how far into it
 * the wall clock says we are. Pure so the player can be checked without a device or a real clock.
 *
 * The schedule is a daily loop, which is what makes the player "live": there is nothing to seek,
 * and the same second of the day always finds the same clip at the same position on every device.
 */
object ChannelLive {

    data class Playing(val slot: ChannelSlot, val index: Int, val offsetSeconds: Long)

    /**
     * The clip on air at [minuteOfDay]:[secondOfMinute], on a **back-to-back** timeline: each clip
     * plays its own length and the next one starts the moment it ends, with no gap and no replay.
     *
     * The lineup's `start` fields say when the first clip of the day begins; after that the
     * schedule is a sequence, not a set of fixed appointments. A 58-second filler at 00:00 must be
     * followed by what the file lists next, not loop until the evening — and a clip that runs past
     * midnight simply wraps into the next day's count. The whole sequence repeats each day.
     */
    fun playing(slots: List<ChannelSlot>, minuteOfDay: Int, secondOfMinute: Int): Playing? {
        if (slots.isEmpty()) return null
        val now = (minuteOfDay.coerceIn(0, 1439) * 60L) + secondOfMinute.coerceIn(0, 59)
        val total = totalSeconds(slots)
        // Where the day's own cycle is now: the first clip's start is the anchor, so before it
        // the previous cycle is still running.
        val position = (((now - slots.first().startSecond) % total) + total) % total
        var walked = 0L
        slots.forEachIndexed { index, slot ->
            val length = slot.seconds.coerceAtLeast(1).toLong()
            if (position < walked + length) {
                return Playing(slot, index, position - walked)
            }
            walked += length
        }
        // Only reachable on rounding; the last clip owns the tail.
        val last = slots.last()
        return Playing(last, slots.lastIndex, (position - walked + last.seconds).coerceAtLeast(0))
    }

    /** When each clip is on air on the same back-to-back timeline, in the file's order. */
    data class Window(val index: Int, val slot: ChannelSlot, val startSecond: Int, val endSecond: Int)

    fun windows(slots: List<ChannelSlot>): List<Window> {
        var cursor = slots.firstOrNull()?.startSecond ?: 0
        return slots.mapIndexed { index, slot ->
            val length = slot.seconds.coerceAtLeast(1)
            val window = Window(index, slot, ((cursor % SECONDS_PER_DAY.toInt()) + SECONDS_PER_DAY.toInt()) % SECONDS_PER_DAY.toInt(),
                ((cursor + length) % SECONDS_PER_DAY).toInt())
            cursor += length
            window
        }
    }

    private fun totalSeconds(slots: List<ChannelSlot>): Long =
        slots.sumOf { it.seconds.coerceAtLeast(1).toLong() }.coerceAtLeast(1L)

    /**
     * True when the newly published schedule still has [playingUrl] on air, so a background
     * refresh must not restart what the viewer is watching — the clip may have moved to another
     * slot or its neighbours may have been edited, and neither is a reason to cut the broadcast.
     */
    fun keepsPlaying(playingUrl: String?, playing: Playing?): Boolean =
        playingUrl != null && playing != null && playing.slot.url == playingUrl

    /** The clip that follows [index] in the lineup, wrapping to the top of the schedule. */
    fun next(slots: List<ChannelSlot>, index: Int): Int =
        if (slots.isEmpty()) 0 else (index + 1) % slots.size

    /** The programme after the one on air, and how long the channel has left on the current one. */
    data class Next(val slot: ChannelSlot, val index: Int, val startsInSeconds: Long)

    /**
     * The clip that follows the one on air at [secondOfDay], with the seconds until it starts on the
     * back-to-back timeline. Null for a lineup with fewer than two clips (there is no other
     * programme to prepare) or an empty one.
     *
     * The clock is the only input: a caller can use this to start preparing the next programme
     * before the boundary without reading the player's state.
     */
    fun nextSlot(slots: List<ChannelSlot>, secondOfDay: Int): Next? {
        if (slots.size <= 1) return null
        val now = secondOfDay.coerceIn(0, (SECONDS_PER_DAY - 1).toInt())
        val playing = playing(slots, now / 60, now % 60) ?: return null
        val index = next(slots, playing.index)
        if (index == playing.index) return null
        val remaining = slots[playing.index].seconds.coerceAtLeast(1).toLong() -
            playing.offsetSeconds
        return Next(slots[index], index, remaining.coerceAtLeast(0L))
    }

    private const val SECONDS_PER_DAY = 86_400L
}
