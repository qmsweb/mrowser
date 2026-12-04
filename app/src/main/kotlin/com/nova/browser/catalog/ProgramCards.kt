package com.nova.browser.catalog

/**
 * The channel's programme guide as ticker cards: what is on air now, what follows, and the next
 * few after it. Pure — the wall clock is a second of the day, so the wording of a card at 16:43:00
 * is the same on every device and can be checked without one.
 *
 * A day's schedule loops, so "next" wraps to the top; a slot that runs past midnight reports its
 * end time modulo the day.
 */
object ProgramCards {

    const val UPCOMING = 2

    /**
     * "الآن: …", "التالي: …", then plain upcoming titles, each with its air time. The times come
     * from the same back-to-back timeline the player uses ([ChannelLive.windows]), so a card never
     * promises an appointment the broadcast does not keep.
     */
    fun build(slots: List<ChannelSlot>, secondOfDay: Int, upcoming: Int = UPCOMING): List<String> {
        if (slots.isEmpty()) return emptyList()
        // The schedule file is sorted by start, but the cards must not depend on that: a
        // hand-written test list or an edited file should still read in the right order.
        val sorted = slots.sortedBy { it.startSecond }
        val windows = ChannelLive.windows(sorted)
        val now = ((secondOfDay % DAY) + DAY) % DAY
        val playing = ChannelLive.playing(sorted, now / 60, now % 60) ?: return emptyList()
        val index = playing.index
        val cards = ArrayList<String>(upcoming + 2)
        val current = windows[index]
        if (current.slot.title.isNotBlank()) {
            cards += "الآن: ${current.slot.title} — حتى ${clock(current.endSecond)}"
        }
        for (step in 1..upcoming) {
            val window = windows[(index + step) % windows.size]
            if (window.slot.title.isBlank()) continue
            val label = if (step == 1) "التالي: ${window.slot.title}" else window.slot.title
            cards += "$label — ${clock(window.startSecond)} إلى ${clock(window.endSecond)}"
        }
        return cards
    }

    /**
     * Programme card, family message, programme card… so the guide does not read as a solid block
     * and the messages are seen without waiting for the schedule to run out.
     */
    fun interleave(cards: List<String>, messages: List<String>): List<String> {
        if (cards.isEmpty()) return messages
        if (messages.isEmpty()) return cards
        val out = ArrayList<String>(cards.size + messages.size)
        cards.forEachIndexed { i, card ->
            out += card
            if (i < messages.size) out += messages[i]
        }
        // Any messages beyond one per card still deserve a turn.
        if (messages.size > cards.size) out += messages.drop(cards.size)
        return out
    }

    /** "16:43" — the same 24-hour reading the guide files use. */
    fun clock(secondOfDay: Int): String {
        val s = ((secondOfDay % DAY) + DAY) % DAY
        val h = s / 3600
        val m = (s % 3600) / 60
        return "$h:" + m.toString().padStart(2, '0')
    }

    private const val DAY = 86_400
}
