package com.ipvio.stream

/**
 * T-096: when background work may run, measured from the last remote key. Pure logic, no Android imports, covered by JVM
 * tests. Times are milliseconds of one monotonic clock (the app uses `SystemClock.uptimeMillis`, the same clock as the
 * time of a key event). A last key time of 0 or less means "no key pressed yet".
 *
 * Background work (genre detection, search index, TV guide download, update check) used the CPU while the viewer moved
 * through the menus. Now it waits for a calm moment: no key for a short time.
 */
object CalmLogic {
    /** Genre detection pauses between two batches while a key was pressed within this time. */
    const val QUIET_MS = 3_000L

    /** The genre detection never waits longer than this per batch, so constant key presses cannot stop it for good. */
    const val PAUSE_MAX_MS = 30_000L

    /** The home screen takes new genre data over only after this time without a key (rows can change order). */
    const val HOME_QUIET_MS = 8_000L

    /** Start jobs wait for this time without a key before they begin. */
    const val START_QUIET_MS = 2_000L

    /** A start job waits at most this long for a calm moment, then it runs anyway. */
    const val START_WAIT_MAX_MS = 60_000L

    /** Titles between two version steps of the genre detection (before: 8 batches of 12 = 96). */
    const val TITLES_PER_STEP = 96

    fun isCalm(nowMs: Long, lastKeyMs: Long, quietMs: Long): Boolean = lastKeyMs <= 0L || nowMs - lastKeyMs >= quietMs

    /** True while a job should go on waiting: not calm yet and the longest wait not reached. */
    fun keepWaiting(nowMs: Long, lastKeyMs: Long, quietMs: Long, waitedMs: Long, maxMs: Long): Boolean =
        !isCalm(nowMs, lastKeyMs, quietMs) && waitedMs < maxMs

    /** TMDB requests of the genre detection at the same time: fewer on weak devices ([light]). Before: always 12. */
    fun genreBatch(light: Boolean): Int = if (light) 4 else 12

    /** Pause between two batches of the genre detection. Before: always 150 ms. */
    fun genrePauseMs(light: Boolean): Long = if (light) 400L else 150L

    /** Batches between two version steps, so a version step still comes about every [TITLES_PER_STEP] titles. */
    fun batchesPerStep(batch: Int): Int = maxOf(1, TITLES_PER_STEP / maxOf(1, batch))
}
