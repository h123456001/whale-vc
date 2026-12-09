package com.rvc.app.pthimport

import org.junit.Assert.*
import org.junit.Test

class PthTierPolicyTest {
    @Test fun defaultsToStdFastTier() = assertEquals(listOf("std"), PthTierPolicy.selected("std", false))
    @Test fun preferredB50BuildsOnlyB50ByDefault() = assertEquals(listOf("b50"), PthTierPolicy.selected("b50", false))
    @Test fun explicitDualTierBuildPreservesStableOrder() = assertEquals(listOf("std", "b50"), PthTierPolicy.selected("b50", true))
    @Test fun invalidPreferredTierRejected() { assertThrows(IllegalArgumentException::class.java) { PthTierPolicy.selected("unknown", false) } }
    @Test fun singleTierProgressIsMonotonicAndBounded() {
        val progress = (0..100).map { PthTierPolicy.singleTierPercent(it / 100f) }
        assertEquals(12, progress.first()); assertEquals(95, progress.last())
        assertTrue(progress.zipWithNext().all { (a, b) -> b >= a })
    }
    @Test fun singleTierProgressClampsNonFiniteValues() {
        assertEquals(12, PthTierPolicy.singleTierPercent(Float.NEGATIVE_INFINITY))
        assertEquals(95, PthTierPolicy.singleTierPercent(Float.POSITIVE_INFINITY))
    }
}
