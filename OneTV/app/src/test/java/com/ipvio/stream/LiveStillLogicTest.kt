package com.ipvio.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveStillLogicTest {
    @Test fun fileNameIsStableSafeAndDifferentPerChannel() {
        val a = LiveStillLogic.fileName("http://h/live/u/p/1.ts")
        assertEquals(a, LiveStillLogic.fileName("http://h/live/u/p/1.ts"))
        assertNotEquals(a, LiveStillLogic.fileName("http://h/live/u/p/2.ts"))
        assertTrue(a.matches(Regex("[0-9a-f]{40}\\.jpg")))
    }

    @Test fun blackAndFlatPicturesAreBlank() {
        assertTrue(LiveStillLogic.isBlank(IntArray(100) { 0xFF000000.toInt() }))
        assertTrue(LiveStillLogic.isBlank(IntArray(100) { 0xFF808080.toInt() }))
        assertTrue(LiveStillLogic.isBlank(IntArray(0)))
    }

    @Test fun aRealPictureIsNotBlank() {
        val px = IntArray(100) { i -> if (i % 2 == 0) 0xFF203040.toInt() else 0xFFC0B0A0.toInt() }
        assertFalse(LiveStillLogic.isBlank(px))
    }

    @Test fun oldestFilesAreDeletedAboveTheLimit() {
        val files = (1..5).map { "f$it" to it.toLong() }
        assertEquals(listOf("f1", "f2"), LiveStillLogic.toDelete(files, 3))
        assertTrue(LiveStillLogic.toDelete(files, 5).isEmpty())
    }

    @Test fun picturesAreSmall16By9() {
        assertEquals(16f / 9f, LiveStillLogic.W.toFloat() / LiveStillLogic.H, 0.01f)
        assertTrue(LiveStillLogic.CAPTURE_EVERY_MS >= 60_000L)
    }
}
