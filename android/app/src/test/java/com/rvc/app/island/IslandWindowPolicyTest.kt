package com.rvc.app.island

import org.junit.Assert.*
import org.junit.Test

class IslandWindowPolicyTest {
    @Test fun collapsedPlacementUsesSavedAnchorWithWrapContent() {
        val anchor=CutoutAnchorCalculator.AnchorPx(412,27)
        assertEquals(IslandWindowPolicy.Placement(IslandWindowPolicy.Width.WRAP_CONTENT,412,27),IslandWindowPolicy.forExpanded(false,anchor))
    }
    @Test fun expandedPlacementIsFullWidthAtTopStartAndDoesNotMutateAnchor() {
        val saved=CutoutAnchorCalculator.AnchorPx(412,27)
        val expanded=IslandWindowPolicy.forExpanded(true,saved)
        assertEquals(IslandWindowPolicy.Placement(IslandWindowPolicy.Width.MATCH_PARENT,0,27),expanded)
        assertEquals(CutoutAnchorCalculator.AnchorPx(412,27),saved)
    }
    @Test fun collapseRestoresExactCollapsedAnchorAfterExpansion() {
        val original=CutoutAnchorCalculator.AnchorPx(301,19)
        val expand=IslandWindowPolicy.forExpanded(true,original)
        assertEquals(0,expand.x)
        assertEquals(original,run { IslandWindowPolicy.forExpanded(false,original).let { CutoutAnchorCalculator.AnchorPx(it.x,it.y) } })
    }
    @Test fun volumeOnlyCollapsedIsEightDpMicroDotAndNotTouchableButExpandedRestoresTouch() {
        val anchor=CutoutAnchorCalculator.AnchorPx(410,72)
        val collapsed=IslandWindowPolicy.forMode(false,IslandTriggerMode.VOLUME_KEY_ONLY,anchor)
        assertEquals(anchor.x,collapsed.x);assertEquals(anchor.y,collapsed.y)
        assertTrue(collapsed.microDot);assertTrue(collapsed.notTouchable)
        val expanded=IslandWindowPolicy.forMode(true,IslandTriggerMode.VOLUME_KEY_ONLY,anchor)
        assertFalse(expanded.microDot);assertFalse(expanded.notTouchable)
        assertEquals(IslandWindowPolicy.Width.MATCH_PARENT,expanded.width)
    }

    @Test fun touchAndHybridCollapsedModesRemainTouchableAndNotMicroDots() {
        for(mode in listOf(IslandTriggerMode.TOUCH_ONLY,IslandTriggerMode.HYBRID)) {
            val placement=IslandWindowPolicy.forMode(false,mode,CutoutAnchorCalculator.AnchorPx(1,6))
            assertFalse(placement.microDot);assertFalse(placement.notTouchable)
        }
    }
}
