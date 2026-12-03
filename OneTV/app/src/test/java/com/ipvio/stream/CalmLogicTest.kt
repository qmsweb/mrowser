package com.ipvio.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CalmLogicTest {
    @Test fun calmWhenNoKeyWasPressedYet() {
        assertTrue(CalmLogic.isCalm(nowMs = 1_000L, lastKeyMs = 0L, quietMs = CalmLogic.QUIET_MS))
    }

    @Test fun notCalmRightAfterAKey() {
        assertFalse(CalmLogic.isCalm(nowMs = 10_000L, lastKeyMs = 9_000L, quietMs = 3_000L))
    }

    @Test fun calmOnceTheQuietTimeHasPassed() {
        assertTrue(CalmLogic.isCalm(nowMs = 12_000L, lastKeyMs = 9_000L, quietMs = 3_000L))
    }

    @Test fun keepWaitingStopsAtTheLimitEvenWhileKeysArePressed() {
        assertTrue(CalmLogic.keepWaiting(10_000L, 9_900L, 3_000L, waitedMs = 0L, maxMs = 30_000L))
        assertFalse(CalmLogic.keepWaiting(10_000L, 9_900L, 3_000L, waitedMs = 30_000L, maxMs = 30_000L))
    }

    @Test fun keepWaitingStopsWhenCalm() {
        assertFalse(CalmLogic.keepWaiting(20_000L, 9_000L, 3_000L, waitedMs = 0L, maxMs = 30_000L))
    }

    @Test fun weakDevicesQueryFewerTitlesAtOnceWithALongerPause() {
        assertEquals(12, CalmLogic.genreBatch(light = false))
        assertEquals(4, CalmLogic.genreBatch(light = true))
        assertEquals(150L, CalmLogic.genrePauseMs(light = false))
        assertTrue(CalmLogic.genrePauseMs(light = true) > CalmLogic.genrePauseMs(light = false))
    }

    @Test fun versionStepStaysAboutEvery96Titles() {
        assertEquals(8, CalmLogic.batchesPerStep(12))   // as before
        assertEquals(24, CalmLogic.batchesPerStep(4))
        assertEquals(1, CalmLogic.batchesPerStep(500))
        assertEquals(96, CalmLogic.batchesPerStep(0))
    }

    @Test fun homeWaitsLongerThanTheBackgroundPause() {
        assertTrue(CalmLogic.HOME_QUIET_MS > CalmLogic.QUIET_MS)
        assertTrue(CalmLogic.START_WAIT_MAX_MS >= CalmLogic.PAUSE_MAX_MS)
    }
}
