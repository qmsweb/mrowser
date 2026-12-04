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
     * The clip on air at [minuteOfDay]:[secondOfMinute]. Before the day's first slot the previous
     * day's last slot is still running ([startSecond] + 24h), and a clip that has outrun its own
     * length simply loops until the next slot starts — the mock's stand-in for a channel that has
     * nothing else to show. Starts carry seconds, not minutes: back-to-back episodes do not land on
     * minute boundaries, and a floored start would either cut the tail or replay the head.
     */
    fun playing(slots: List<ChannelSlot>, minuteOfDay: Int, secondOfMinute: Int): Playing? {
        if (slots.isEmpty()) return null
        val now = (minuteOfDay.coerceIn(0, 1439) * 60L) + secondOfMinute.coerceIn(0, 59)
        val index = slots.indexOfLast { it.startSecond <= now }.let {
            if (it >= 0) it else slots.lastIndex
        }
        val slot = slots[index]
        var offset = now - slot.startSecond
        if (offset < 0) offset += SECONDS_PER_DAY
        val length = slot.seconds.coerceAtLeast(1).toLong()
        return Playing(slot, index, offset % length)
    }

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

    private const val SECONDS_PER_DAY = 86_400L
}
