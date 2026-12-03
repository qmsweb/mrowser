package com.ipvio.stream

/** T-093: timing rules for background work after a start (pure logic, BgWorkLogicTest). */
object BgWorkLogic {
    /** Linux nice value of a thread while it does background work ([BgWork]); the screens run at 0 or better. Below 10 on purpose. */
    const val NICE = 5

    /**
     * Longest wait of the genre detection, the search index and the movie source index for a running playlist load. A new
     * list restarts them anyway, so work done during the load would be thrown away; a load that hangs must not stop them.
     */
    const val LIST_WAIT_MAX_MS = 120_000L

    /** True while the background job should keep waiting for the playlist load ([loading]) after [waitedMs]. */
    fun keepWaiting(loading: Boolean, waitedMs: Long): Boolean = loading && waitedMs < LIST_WAIT_MAX_MS
}
