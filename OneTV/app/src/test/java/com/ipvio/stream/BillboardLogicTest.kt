package com.ipvio.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BillboardLogicTest {
    @Test fun titlesAreSmallerThanBefore() {
        assertEquals(64, BillboardLogic.titleSp(10))
        assertEquals(52, BillboardLogic.titleSp(30))
        assertEquals(42, BillboardLogic.titleSp(60))
        assertTrue(BillboardLogic.titleSp(1) < 84)
    }

    @Test fun longerTitlesNeverGetBigger() {
        var prev = Int.MAX_VALUE
        for (n in 0..80) { val s = BillboardLogic.titleSp(n); assertTrue(s <= prev); prev = s }
    }

    @Test fun lineHeightIsAboveTheSize() {
        for (n in listOf(5, 30, 60)) { val s = BillboardLogic.titleSp(n); assertTrue(BillboardLogic.titleLineSp(s) > s) }
    }

    @Test fun previewStaysInContinueWatchingMyListAndRecentlyWatched() {
        for (k in listOf("resume", "res1", "res2", "wl1", "wl2", "hr1", "hr2", "hist", "wl", "newm", "pop1")) assertTrue(k, BillboardLogic.showsFor(k))
    }

    @Test fun previewIsHiddenOnSlideshowTilesAndHints() {
        for (k in listOf("hero", "top", "tiles", "hero1", "top2", "hint1")) assertFalse(k, BillboardLogic.showsFor(k))
    }

    @Test fun descriptionGetsThreeLines() {
        assertEquals(3, BillboardLogic.DESC_LINES)
    }

    @Test fun liveRowShowsThePreview() {
        assertTrue(BillboardLogic.showsFor("chnow"))
    }

    @Test fun showProgressIsClampedAndSafe() {
        assertEquals(0.5f, BillboardLogic.progress(150, 100, 200), 0.0001f)
        assertEquals(0f, BillboardLogic.progress(50, 100, 200), 0.0001f)
        assertEquals(1f, BillboardLogic.progress(500, 100, 200), 0.0001f)
        assertEquals(0f, BillboardLogic.progress(150, 200, 200), 0.0001f)
    }

    @Test fun livePreviewWaitsAndStaysSmall() {
        assertTrue(BillboardLogic.LIVE_PREVIEW_DELAY_MS >= 1_000L)
        assertTrue(BillboardLogic.LIVE_PREVIEW_MAX_H <= 720)
    }

    @Test fun classicHomeKeepsTheOldRules() {
        assertEquals(84, BillboardLogic.titleSp(10, classic = true))
        assertEquals(66, BillboardLogic.titleSp(30, classic = true))
        assertEquals(54, BillboardLogic.titleSp(60, classic = true))
        assertEquals(2, BillboardLogic.descLines(true))
        for (k in listOf("resume", "res1", "wl2", "hr1", "chnow")) assertFalse(k, BillboardLogic.showsFor(k, classic = true))
        assertTrue(BillboardLogic.showsFor("newm", classic = true))
        assertFalse(BillboardLogic.liveInPreview(true))
    }

    @Test fun newHomeIsTheDefaultRules() {
        assertEquals(BillboardLogic.titleSp(10), BillboardLogic.titleSp(10, classic = false))
        assertTrue(BillboardLogic.showsFor("chnow", classic = false))
        assertTrue(BillboardLogic.liveInPreview(false))
    }

    // T-107

    @Test fun newHomeHasNoTilesAndLiveRowUnderTheBigPicture() {
        val order = listOf("hero", "tiles", "resume", "chnow", "newm")
        assertEquals(listOf("hero", "chnow", "resume", "newm"), BillboardLogic.homeOrder(order, classic = false))
        assertEquals(order, BillboardLogic.homeOrder(order, classic = true))
    }

    @Test fun homeOrderDropsTilesAlsoWithoutLiveRow() {
        assertEquals(listOf("hero", "chnow"), BillboardLogic.homeOrder(listOf("hero", "chnow", "tiles"), false))
        assertEquals(listOf("hero", "newm"), BillboardLogic.homeOrder(listOf("hero", "tiles", "newm"), false))
    }

    @Test fun heroFillsScreenDownToLiveRow() {
        assertEquals(540, BillboardLogic.heroHeightDp(700, classic = true, default = 540))
        assertEquals(540, BillboardLogic.heroHeightDp(700, classic = false, default = 540))
        assertEquals(600, BillboardLogic.heroHeightDp(830, classic = false, default = 540))
        assertEquals(BillboardLogic.MAX_HERO_DP, BillboardLogic.heroHeightDp(2000, classic = false, default = 540))
    }

    @Test fun calmButtonsMoveBetweenTwoPositions() {
        assertEquals(BillboardLogic.CALM_STOP, BillboardLogic.calmMove(BillboardLogic.CALM_PLAY, 1))
        assertEquals(BillboardLogic.CALM_STOP, BillboardLogic.calmMove(BillboardLogic.CALM_STOP, 1))
        assertEquals(BillboardLogic.CALM_PLAY, BillboardLogic.calmMove(BillboardLogic.CALM_STOP, -1))
        assertEquals(BillboardLogic.CALM_PLAY, BillboardLogic.calmMove(BillboardLogic.CALM_PLAY, -1))
    }

    @Test fun calmOnlyWhileTrailerIsReallyShown() {
        assertTrue(BillboardLogic.calmWanted(true, true, false))
        assertFalse(BillboardLogic.calmWanted(false, true, false))
        assertFalse(BillboardLogic.calmWanted(true, false, false))
        assertFalse(BillboardLogic.calmWanted(true, true, true))
    }

    @Test fun newHomeShowsEightPostersUnlessSmallOrClassic() {
        assertEquals(8, BillboardLogic.posterPerRow(2, classic = false))
        assertEquals(8, BillboardLogic.posterPerRow(1, classic = false))
        assertEquals(0, BillboardLogic.posterPerRow(0, classic = false))
        assertEquals(0, BillboardLogic.posterPerRow(2, classic = true))
    }

    @Test fun cinemaViewKeepsRowsLowerThanClassic() {
        assertEquals(0.5f, BillboardLogic.rowPivot(true), 0f)
        assertTrue(BillboardLogic.rowPivot(false) > 0.5f)
        assertTrue(BillboardLogic.rowPivot(false) < 0.75f)
    }
}
