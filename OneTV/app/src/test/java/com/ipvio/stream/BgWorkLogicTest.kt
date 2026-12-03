package com.ipvio.stream

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BgWorkLogicTest {
    @Test fun niceValue_staysOutOfTheBackgroundCpuGroup() {
        assertTrue(BgWorkLogic.NICE in 1..9)
    }

    @Test fun waitsOnlyWhileLoadingAndAtMostTheLimit() {
        assertTrue(BgWorkLogic.keepWaiting(true, 0L))
        assertFalse(BgWorkLogic.keepWaiting(false, 0L))
        assertFalse(BgWorkLogic.keepWaiting(true, BgWorkLogic.LIST_WAIT_MAX_MS))
    }
}
