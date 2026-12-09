package com.rvc.app.pthimport

/** Pure policies for tier selection/progress in the on-device PTH converter. */
object PthTierPolicy {
    fun selected(preferredTier: String, buildBothTiers: Boolean): List<String> {
        require(preferredTier == "std" || preferredTier == "b50") { "preferredTier must be std or b50" }
        return if (buildBothTiers) listOf("std", "b50") else listOf(preferredTier)
    }
    fun singleTierPercent(fraction: Float): Int = (12f + fraction.coerceIn(0f, 1f) * 83f).toInt().coerceIn(12, 95)
}
