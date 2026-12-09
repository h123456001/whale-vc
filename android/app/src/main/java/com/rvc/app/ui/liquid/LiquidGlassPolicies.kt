/*
 * Copyright (C) 2026 WhaleVC contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.rvc.app.ui.liquid

import kotlin.math.roundToInt

/** Pure policies for the liquid tab bar; Compose/Android wrappers stay outside JVM logic. */
internal object LiquidGlassPolicies {
    const val TAB_COUNT = 5
    const val RUBBER_BAND_DP = 4f
    const val PRESSED_SCALE = 78f / 56f

    fun clampIndex(index: Int, tabsCount: Int = TAB_COUNT): Int = index.coerceIn(0, (tabsCount - 1).coerceAtLeast(0))
    fun indexAt(x: Float, width: Float, tabsCount: Int = TAB_COUNT): Int {
        if (tabsCount <= 1 || width <= 0f) return 0
        return clampIndex(((x.coerceIn(0f, width) / width * tabsCount) - .5f).roundToInt(), tabsCount)
    }
    fun rubberBand(overrunPx: Float, density: Float): Float {
        if (overrunPx == 0f || density <= 0f) return 0f
        val max = RUBBER_BAND_DP * density
        val amount = kotlin.math.abs(overrunPx)
        val resisted = max * (1f - 1f / (amount / max + 1f))
        return resisted.coerceAtMost(max) * kotlin.math.sign(overrunPx)
    }
    fun snapPosition(x: Float, width: Float, tabsCount: Int = TAB_COUNT): Int = indexAt(x, width, tabsCount)
    fun springTargets() = listOf(
        SpringTarget(1f, 1000f, .001f), SpringTarget(.5f, 300f, .01f),
        SpringTarget(1f, 1000f, .001f), SpringTarget(.6f, 250f, .001f), SpringTarget(.7f, 250f, .001f),
    )
}
internal data class SpringTarget(val dampingRatio: Float, val stiffness: Float, val visibilityThreshold: Float)
