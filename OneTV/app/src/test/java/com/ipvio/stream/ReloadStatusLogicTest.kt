package com.ipvio.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReloadStatusLogicTest {
    @Test fun unknownSizeGivesNoFraction() {
        assertNull(ReloadStatusLogic.fraction(total = -1L, read = 500L, done = false))
    }

    @Test fun knownSizeGivesShareBelowOneUntilDone() {
        assertEquals(0.5f, ReloadStatusLogic.fraction(1000L, 500L, false)!!, 0.0001f)
        assertEquals(0.99f, ReloadStatusLogic.fraction(1000L, 5000L, false)!!, 0.0001f)
        assertEquals(1f, ReloadStatusLogic.fraction(-1L, 0L, true)!!, 0.0001f)
    }

    @Test fun doneOnlyAfterASeenLoadWithoutError() {
        assertTrue(ReloadStatusLogic.showDone(wasLoading = true, loading = false, error = null))
        assertFalse(ReloadStatusLogic.showDone(wasLoading = true, loading = false, error = "HTTP 500"))
        assertFalse(ReloadStatusLogic.showDone(wasLoading = false, loading = false, error = null))
        assertFalse(ReloadStatusLogic.showDone(wasLoading = true, loading = true, error = null))
    }
}
