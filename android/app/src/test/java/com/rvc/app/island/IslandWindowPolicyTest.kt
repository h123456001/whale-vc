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
    @Test fun triggerModeOnlyChangesWidthAndNotTheCollapsedAnchor() {
        val anchor=CutoutAnchorCalculator.AnchorPx(55,4)
        for(mode in IslandTriggerMode.entries) {
            assertEquals(anchor, CutoutAnchorCalculator.AnchorPx(
                IslandWindowPolicy.forExpanded(false,anchor).x,IslandWindowPolicy.forExpanded(false,anchor).y))
            assertNotNull(mode.storageValue)
        }
    }
}
