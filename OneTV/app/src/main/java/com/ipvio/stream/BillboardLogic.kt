package com.ipvio.stream

/**
 * T-103: rules of the big preview on the home screen (billboard). Pure logic, no Android imports, covered by JVM tests.
 */
object BillboardLogic {
    /**
     * Title size in design points by title length. Before: 84 / 66 / 54, which the maintainer found too big (1 Dec 2026).
     * The title stays on one line (long titles get smaller).
     */
    fun titleSp(length: Int): Int = when {
        length <= 24 -> 64
        length <= 34 -> 52
        else -> 42
    }

    /** Line height for [titleSp]: a little above the size, so a single line does not jump when the size changes. */
    fun titleLineSp(size: Int): Int = size + 8

    /** Lines of the description under the title (before: 2). */
    const val DESC_LINES = 3

    /** Characters of the description before it is shortened (before: 170). */
    const val DESC_CHARS = 240

    /**
     * Rows (LazyColumn keys) during which the big preview is not shown: the slideshow at the top, the quick tiles and hints.
     * T-104: the Live TV row ("chnow") shows the preview too (channel info and a muted channel preview). Before T-103 also "Continue watching", "My list" and
     * "Recently watched" were left out; now the preview stays while the focus is in any movie or series row.
     */
    val HIDDEN_ROWS: Set<String> = setOf("hero", "top", "tiles", "hero1", "hero2", "top1", "top2", "hint1", "hint2")

    fun showsFor(rowKey: String?): Boolean = rowKey !in HIDDEN_ROWS

    /** T-104: rest on a live card this long before the channel plays muted in the big preview. */
    const val LIVE_PREVIEW_DELAY_MS = 1_500L

    /** T-104: largest picture of the live preview (it is a preview: less data and decoding work than the full player). */
    const val LIVE_PREVIEW_MAX_W = 1280
    const val LIVE_PREVIEW_MAX_H = 720
    const val LIVE_PREVIEW_MAX_BITRATE = 4_000_000

    /** T-104: share of a show that has run at [nowSec] (0..1); 0 when the times are unknown. */
    fun progress(nowSec: Long, start: Long, end: Long): Float =
        if (end <= start) 0f else ((nowSec - start).toFloat() / (end - start)).coerceIn(0f, 1f)

    // ───────── T-106: "Classic" home screen (Settings > View): the preview as before T-103 / T-104 ─────────

    /** Rows without preview in the classic home screen (the list before T-103). */
    val CLASSIC_HIDDEN_ROWS: Set<String> = setOf(
        "hero", "top", "tiles", "resume", "chnow", "hero1", "hero2", "top1", "top2", "res1", "res2", "wl1", "wl2", "hr1", "hr2", "hint1", "hint2"
    )

    fun showsFor(rowKey: String?, classic: Boolean): Boolean = if (classic) rowKey !in CLASSIC_HIDDEN_ROWS else showsFor(rowKey)

    /** Title size before T-103 (84 / 66 / 54). */
    fun titleSp(length: Int, classic: Boolean): Int =
        if (!classic) titleSp(length) else if (length <= 24) 84 else if (length <= 34) 66 else 54

    fun titleLineSp(size: Int, classic: Boolean): Int = if (classic) 84 else titleLineSp(size)

    fun descLines(classic: Boolean): Int = if (classic) 2 else DESC_LINES
    fun descChars(classic: Boolean): Int = if (classic) 170 else DESC_CHARS

    /** Live channels mark the preview (channel info, muted preview, still pictures) only in the new home screen. */
    fun liveInPreview(classic: Boolean): Boolean = !classic

    // ───────── T-107: first view of the new home screen and the calm trailer ─────────

    /**
     * Order of the home blocks. The new home screen has no quick tiles (Live TV, Movies, Series, Favorites ...; the sidebar does
     * that): "tiles" is dropped, and the Live TV row ("chnow") takes its place directly under the big picture (reference picture).
     * Every other block keeps its place. Classic is returned unchanged.
     */
    fun homeOrder(order: List<String>, classic: Boolean): List<String> {
        if (classic) return order
        val t = order.indexOf("tiles")
        val c = order.indexOf("chnow")
        val moved = if (t >= 0 && c > t) order.toMutableList().also { it[t] = "chnow"; it[c] = "tiles" } else order
        return moved.filter { it != "tiles" }
    }

    /** Height of the big picture on the home start page, in design points: the screen minus the Live TV row (title and cards). */
    fun heroHeightDp(screenDp: Int, classic: Boolean, default: Int): Int =
        if (classic) default else (screenDp - LIVE_ROW_DP).coerceIn(default, MAX_HERO_DP)

    /** Poster cards per row in the new home screen (maintainer, 1 Dec 2026: about 8 per screen); 0 = the size setting decides. */
    const val POSTERS_PER_ROW = 8

    fun posterPerRow(cardSize: Int, classic: Boolean): Int = if (classic || cardSize <= 0) 0 else POSTERS_PER_ROW

    /** Where the top edge of the selected row sits (share of the screen height): the cinema view keeps the rows low, with a gap below. */
    fun rowPivot(classic: Boolean): Float = if (classic) 0.5f else CINEMA_PIVOT
    const val CINEMA_PIVOT = 0.66f

    const val LIVE_ROW_DP = 230
    const val MAX_HERO_DP = 640

    /** Calm trailer: no key for this long while the trailer is on the screen, then everything but the two buttons fades out. */
    const val CALM_IDLE_MS = 3_000L
    const val CALM_FADE_MS = 700
    const val CALM_WAKE_MS = 250

    /** Buttons of the calm trailer. */
    const val CALM_PLAY = 0
    const val CALM_STOP = 1

    /** Left / Right move between the two buttons; the result always stays 0 or 1. */
    fun calmMove(sel: Int, dx: Int): Int = (sel + dx).coerceIn(CALM_PLAY, CALM_STOP)

    /** Calm only while the trailer is really on the screen, the preview is shown and the home screen is not hidden under a page. */
    fun calmWanted(trailerVisible: Boolean, previewShown: Boolean, hidden: Boolean): Boolean = trailerVisible && previewShown && !hidden
}
