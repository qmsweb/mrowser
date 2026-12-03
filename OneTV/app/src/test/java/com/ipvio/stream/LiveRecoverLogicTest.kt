package com.ipvio.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveRecoverLogicTest {
    private val other = 2001
    private val behind = LiveRecoverLogic.BEHIND_LIVE_WINDOW

    @Test fun live_firstRetriesAreQuickAndGrowToTenSeconds() {
        assertEquals(250L, LiveRecoverLogic.retryDelayMs(true, 1, other))
        assertEquals(1_000L, LiveRecoverLogic.retryDelayMs(true, 2, other))
        assertEquals(3_000L, LiveRecoverLogic.retryDelayMs(true, 3, other))
        assertEquals(10_000L, LiveRecoverLogic.retryDelayMs(true, 40, other))
    }

    @Test fun live_behindLiveWindow_rejoinsAtOnceWithoutMessage() {
        assertEquals(0L, LiveRecoverLogic.retryDelayMs(true, 5, behind))
        assertFalse(LiveRecoverLogic.showMessage(true, 5, behind))
    }

    @Test fun vod_keepsThePreviousTiming() {
        assertEquals(1_500L, LiveRecoverLogic.retryDelayMs(false, 1, other))
        assertEquals(4_500L, LiveRecoverLogic.retryDelayMs(false, 3, other))
        assertEquals(15_000L, LiveRecoverLogic.retryDelayMs(false, 50, other))
        assertTrue(LiveRecoverLogic.showMessage(false, 1, other))
    }

    @Test fun live_messageOnlyAfterTheQuietTries() {
        assertFalse(LiveRecoverLogic.showMessage(true, 1, other))
        assertFalse(LiveRecoverLogic.showMessage(true, 2, other))
        assertTrue(LiveRecoverLogic.showMessage(true, 3, other))
    }

    @Test fun stall_liveReconnectsSoonerThanMovies() {
        assertEquals(10_000L, LiveRecoverLogic.stallMs(true))
        assertEquals(30_000L, LiveRecoverLogic.stallMs(false))
    }

    @Test fun serverEnds_counterStartsAgainAfterStablePlayback() {
        val now = 10_000_000L
        assertEquals(6, LiveRecoverLogic.nextEnds(5, now - 10_000L, now))
        assertEquals(1, LiveRecoverLogic.nextEnds(29, now - LiveRecoverLogic.STABLE_MS, now))
        // never ready since the last end: keeps counting, so a stream that ends at once still gives up
        assertEquals(30, LiveRecoverLogic.nextEnds(29, 0L, now))
    }

    @Test fun serverEnds_manyHoursWithAnEndEveryFewMinutesNeverReachTheLimit() {
        var ends = 0
        var t = 0L
        repeat(200) {
            val readyAt = t + 2_000L
            t = readyAt + 5 * 60_000L   // plays 5 minutes, then the server ends the stream
            ends = LiveRecoverLogic.nextEnds(ends, readyAt, t)
            assertTrue(ends <= LiveRecoverLogic.MAX_ENDS)
        }
    }
}
