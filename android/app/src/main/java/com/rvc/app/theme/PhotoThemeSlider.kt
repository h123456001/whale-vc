/*
 * Copyright (C) 2026 WhaleVC contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.rvc.app.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rvc.app.GlassPalette

/** Theme-aware photo control; the active rail and thumb always use GlassPalette.Primary. */
@Composable
fun PhotoThemeSlider(value: Float, valueRange: ClosedFloatingPointRange<Float>, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier) {
    val latestChange = rememberUpdatedState(onValueChange)
    val range = valueRange.endInclusive - valueRange.start
    val insetPx = with(androidx.compose.ui.platform.LocalDensity.current) { 10.dp.toPx() }
    fun valueAt(x: Float, width: Float): Float {
        if (width <= 0f || range <= 0f) return valueRange.start
        val usable = (width - 2f * insetPx).coerceAtLeast(1f)
        return (valueRange.start + ((x - insetPx) / usable).coerceIn(0f, 1f) * range).coerceIn(valueRange.start, valueRange.endInclusive)
    }
    Canvas(
        modifier.fillMaxWidth().height(32.dp)
            .pointerInput(valueRange) { detectTapGestures { latestChange.value(valueAt(it.x, size.width.toFloat())) } }
            .pointerInput(valueRange) { detectDragGestures { change, _ -> latestChange.value(valueAt(change.position.x, size.width.toFloat())); change.consume() } }
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(valueRange), valueRange)
            },
    ) {
        val inset = 10.dp.toPx()
        val y = size.height / 2f
        val end = (size.width - inset).coerceAtLeast(inset)
        val progress = if (range <= 0f) 0f else ((value - valueRange.start) / range).coerceIn(0f, 1f)
        val x = inset + (end - inset) * progress
        drawLine(GlassPalette.LineStrong, Offset(inset, y), Offset(end, y), 4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
        drawLine(GlassPalette.Primary.copy(alpha = .42f), Offset(inset, y), Offset(x, y), 4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
        drawCircle(GlassPalette.Primary, 8.dp.toPx(), Offset(x, y))
        drawCircle(androidx.compose.ui.graphics.Color.White.copy(alpha = .85f), 8.dp.toPx(), Offset(x, y), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
    }
}
