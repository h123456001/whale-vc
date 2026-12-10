package com.rvc.app.island

import org.junit.Assert.*
import org.junit.Test

class IslandHotfixPolicyTest {
    @Test fun corruptLegacyCoordinatesForceV2FirstDisplayReset() {
        for (legacyX in listOf(true, false)) for (legacyY in listOf(true, false)) {
            assertTrue(CutoutAnchorCalculator.shouldResetLegacyAnchor(false, false, legacyX, legacyY))
        }
    }
    @Test fun completeV2AnchorWinsOverAnyLegacyValues() {
        assertFalse(CutoutAnchorCalculator.shouldResetLegacyAnchor(true, true, true, true))
        assertFalse(CutoutAnchorCalculator.shouldResetLegacyAnchor(true, true, false, false))
    }
    @Test fun incompleteV2AnchorAlwaysResetsInsteadOfMixingAxes() {
        assertTrue(CutoutAnchorCalculator.shouldResetLegacyAnchor(true, false, false, false))
        assertTrue(CutoutAnchorCalculator.shouldResetLegacyAnchor(false, true, true, true))
    }
    @Test fun initialCutoutXCentersTheActualPillWidthAroundHole() {
        val hole = listOf(CutoutAnchorCalculator.RectPx(440, 0, 640, 72))
        assertEquals(CutoutAnchorCalculator.AnchorPx(470, 72), CutoutAnchorCalculator.initialCollapsedAnchor(1080, 140, 72, hole, 6))
    }
    @Test fun defaultPlacementHonorsMinimumSixDpTopInsetWithoutCutout() {
        assertEquals(CutoutAnchorCalculator.AnchorPx(470, 6), CutoutAnchorCalculator.initialCollapsedAnchor(1080, 140, 0, emptyList(), 6))
    }
    @Test fun expandedWindowRemainsTouchEnabledInVolumeOnlyMode() {
        assertFalse(IslandWindowPolicy.forMode(true, IslandTriggerMode.VOLUME_KEY_ONLY, CutoutAnchorCalculator.AnchorPx(2,72)).notTouchable)
    }
}
