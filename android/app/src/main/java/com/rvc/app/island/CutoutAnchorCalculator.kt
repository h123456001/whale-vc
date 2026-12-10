package com.rvc.app.island

import kotlin.math.abs

/** Pure screen-pixel geometry for positioning the collapsed overlay against a display cutout. */
object CutoutAnchorCalculator {
    data class RectPx(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width: Int get() = (right - left).coerceAtLeast(0)
        val height: Int get() = (bottom - top).coerceAtLeast(0)
        val centerX: Float get() = (left + right) / 2f
        fun isValid() = right > left && bottom > top
    }
    data class AnchorPx(val x: Int, val y: Int)

    /** Cutout-related areas are provided in display coordinates. `x` is a left-edge offset because host gravity is TOP|START. */
    fun initialCollapsedAnchor(
        displayWidthPx: Int,
        pillWidthPx: Int,
        safeInsetTopPx: Int,
        cutoutRects: List<RectPx>,
        fallbackTopPx: Int = 0,
    ): AnchorPx {
        val displayWidth = displayWidthPx.coerceAtLeast(0)
        val pillWidth = pillWidthPx.coerceIn(0, displayWidth)
        val screenCenter = displayWidth / 2f
        val topRects = cutoutRects.filter { it.isValid() && it.top <= safeInsetTopPx.coerceAtLeast(0) }
        val targetCenter = topRects.minByOrNull { abs(it.centerX - screenCenter) }?.centerX ?: screenCenter
        val x = (targetCenter - pillWidth / 2f).toInt().coerceIn(0, (displayWidth - pillWidth).coerceAtLeast(0))
        return AnchorPx(x, fallbackTopPx.coerceAtLeast(0))
    }

    /** Drag coordinates are left/top offsets under TOP|START gravity. */
    fun clampCollapsedAnchor(x: Int, y: Int, displayWidthPx: Int, displayHeightPx: Int, pillWidthPx: Int, pillHeightPx: Int): AnchorPx =
        AnchorPx(
            x.coerceIn(0, (displayWidthPx - pillWidthPx).coerceAtLeast(0)),
            y.coerceIn(0, (displayHeightPx - pillHeightPx).coerceAtLeast(0)),
        )

    /** A release in the top magnet band returns the capsule to the cutout-centered anchor. */
    fun magnetToTopCutout(
        candidate: AnchorPx,
        displayWidthPx: Int,
        pillWidthPx: Int,
        safeInsetTopPx: Int,
        cutoutRects: List<RectPx>,
        magnetBandPx: Int,
    ): AnchorPx {
        if (candidate.y > magnetBandPx.coerceAtLeast(0)) return candidate
        return initialCollapsedAnchor(displayWidthPx, pillWidthPx, safeInsetTopPx, cutoutRects, fallbackTopPx = 0)
            .copy(y = 0)
    }
}
