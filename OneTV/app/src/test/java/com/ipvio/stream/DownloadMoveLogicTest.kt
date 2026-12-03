package com.ipvio.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadMoveLogicTest {
    @Test
    fun playbackBlocksTheMove() {
        assertEquals(DownloadMoveLogic.MSG_PLAYING, DownloadMoveLogic.reason(playing = true, activeDownloads = 0))
    }

    @Test
    fun runningDownloadsBlockTheMove() {
        assertEquals(DownloadMoveLogic.MSG_ACTIVE, DownloadMoveLogic.reason(playing = false, activeDownloads = 2))
    }

    @Test
    fun nothingRunningAllowsTheMove() {
        assertNull(DownloadMoveLogic.reason(playing = false, activeDownloads = 0))
    }

    @Test
    fun roomNeedsTheMarginOnTop() {
        val gb = 1024L * 1024 * 1024
        assertTrue(DownloadMoveLogic.hasRoom(bytes = 2 * gb, freeBytes = 3 * gb))
        assertFalse(DownloadMoveLogic.hasRoom(bytes = 2 * gb, freeBytes = 2 * gb))
    }

    @Test
    fun emptyDownloadsNeedOnlyTheMargin() {
        assertTrue(DownloadMoveLogic.hasRoom(bytes = 0, freeBytes = DownloadMoveLogic.MARGIN))
        assertEquals(false, DownloadMoveLogic.hasRoom(bytes = 0, freeBytes = DownloadMoveLogic.MARGIN - 1))
    }
}
