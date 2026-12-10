package com.rvc.app.island

import org.junit.Assert.*
import org.junit.Test

class CutoutAnchorCalculatorTest {
    private val rects = listOf(
        CutoutAnchorCalculator.RectPx(440, 0, 640, 72),
        CutoutAnchorCalculator.RectPx(0, 0, 80, 60),
        CutoutAnchorCalculator.RectPx(300, 160, 500, 220),
    )

    @Test fun initialAnchorCentersCapsuleOnTopCutoutBoundingRect() {
        assertEquals(CutoutAnchorCalculator.AnchorPx(470, 72),
            CutoutAnchorCalculator.initialCollapsedAnchor(1080, 140, 72, rects))
    }
    @Test fun noUsableTopCutoutFallsBackToScreenCenter() {
        val lower = listOf(CutoutAnchorCalculator.RectPx(400, 200, 600, 260))
        assertEquals(CutoutAnchorCalculator.AnchorPx(470, 0),
            CutoutAnchorCalculator.initialCollapsedAnchor(1080, 140, 80, lower))
    }
    @Test fun invalidAndZeroWidthCutoutsAreIgnored() {
        val invalid = listOf(CutoutAnchorCalculator.RectPx(500, 0, 500, 80), CutoutAnchorCalculator.RectPx(4, 10, 8, 2))
        assertEquals(CutoutAnchorCalculator.AnchorPx(470, 0),
            CutoutAnchorCalculator.initialCollapsedAnchor(1080, 140, 80, invalid))
    }
    @Test fun veryWideCapsuleIsClampedToDisplay() {
        assertEquals(CutoutAnchorCalculator.AnchorPx(0, 60),
            CutoutAnchorCalculator.initialCollapsedAnchor(100, 240, 70, rects))
    }
    @Test fun cutoutAnchorSitsBelowCutoutAndHonorsMinimumTopInset() {
        assertEquals(CutoutAnchorCalculator.AnchorPx(470, 72),
            CutoutAnchorCalculator.initialCollapsedAnchor(1080, 140, 72, rects, fallbackTopPx = 6))
    }
    @Test fun noCutoutAnchorStillAvoidsTopEdgeWhenMinimumSupplied() {
        assertEquals(CutoutAnchorCalculator.AnchorPx(470, 6),
            CutoutAnchorCalculator.initialCollapsedAnchor(1080, 140, 0, emptyList(), fallbackTopPx = 6))
    }
    @Test fun v2CoordinatesAreKeptAndLegacyCoordinatesIgnoredOnceMigrated() {
        assertFalse(CutoutAnchorCalculator.shouldResetLegacyAnchor(true, true, true, true))
    }
    @Test fun missingEitherV2AxisForcesCleanRecenterEvenIfLegacyValuesExist() {
        assertTrue(CutoutAnchorCalculator.shouldResetLegacyAnchor(false, true, true, true))
        assertTrue(CutoutAnchorCalculator.shouldResetLegacyAnchor(true, false, false, false))
    }
    @Test fun absentAllCoordinatesAlsoRequestsFirstTimeCentering() {
        assertTrue(CutoutAnchorCalculator.shouldResetLegacyAnchor(false, false, false, false))
    }
    @Test fun clampKeepsDragInsideDisplayBounds() {
        assertEquals(CutoutAnchorCalculator.AnchorPx(940, 740),
            CutoutAnchorCalculator.clampCollapsedAnchor(2000, 2000, 1080, 800, 140, 60))
    }
    @Test fun clampHandlesDisplaySmallerThanPill() {
        assertEquals(CutoutAnchorCalculator.AnchorPx(0, 0),
            CutoutAnchorCalculator.clampCollapsedAnchor(50, 50, 80, 40, 160, 60))
    }
    @Test fun topFortyEightDpBandMagnetsToCutoutCenter() {
        val snapped = CutoutAnchorCalculator.magnetToTopCutout(
            CutoutAnchorCalculator.AnchorPx(60, 48), 1080, 140, 72, rects, 48,
        )
        assertEquals(CutoutAnchorCalculator.AnchorPx(470, 72), snapped)
    }
    @Test fun belowTopMagnetBandKeepsUserAnchor() {
        val moved = CutoutAnchorCalculator.AnchorPx(190, 49)
        assertEquals(moved, CutoutAnchorCalculator.magnetToTopCutout(moved, 1080, 140, 72, rects, 48))
    }
    @Test fun topMagnetBandIncludesExactBoundary() {
        assertEquals(CutoutAnchorCalculator.AnchorPx(470, 72),
            CutoutAnchorCalculator.magnetToTopCutout(CutoutAnchorCalculator.AnchorPx(50, 48),1080,140,72,rects,48,6))
    }
    @Test fun magnetCentersWithoutCutout() {
        assertEquals(CutoutAnchorCalculator.AnchorPx(470,0),
            CutoutAnchorCalculator.magnetToTopCutout(CutoutAnchorCalculator.AnchorPx(0,1),1080,140,0,emptyList(),48))
    }
}
