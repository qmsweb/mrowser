package com.nova.browser.player

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerTimeLabelTest {

    @Test fun `formats minutes and seconds with western digits`() =
        assertEquals("01:23 / 45:00", PlayerTimeLabel.format(83_000L, 2_700_000L))

    @Test fun `an hour on either side switches to h mm ss`() {
        assertEquals("1:02:03 / 2:00:00", PlayerTimeLabel.format(3_723_000L, 7_200_000L))
        assertEquals("0:00:10 / 1:00:00", PlayerTimeLabel.format(10_000L, 3_600_000L))
    }

    @Test fun `seconds and minutes are zero padded`() {
        assertEquals("00:00 / 00:05", PlayerTimeLabel.format(0L, 5_000L))
        assertEquals("00:09 / 01:00", PlayerTimeLabel.format(9_000L, 60_000L))
    }

    @Test fun `an unknown duration is dashed`() {
        assertEquals("01:23 / --:--", PlayerTimeLabel.format(83_000L, -1L))
        assertEquals("1:00:00 / --:--:--", PlayerTimeLabel.format(3_600_000L, 0L))
    }

    @Test fun `negative values clamp instead of printing a minus`() {
        assertEquals("00:00 / 02:00", PlayerTimeLabel.format(-5_000L, 120_000L))
        assertEquals("00:00 / --:--", PlayerTimeLabel.format(-5_000L, 0L))
    }

    @Test fun `a position past the duration is clamped to the duration`() =
        assertEquals("01:00 / 01:00", PlayerTimeLabel.format(999_000L, 60_000L))

    @Test fun `milliseconds are truncated, not rounded up`() =
        assertEquals("01:23 / 45:00", PlayerTimeLabel.format(83_999L, 2_700_000L))
}
