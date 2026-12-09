/*
 * Copyright (C) 2026 WhaleVC contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.rvc.app.ui.liquid

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import com.rvc.app.GlassPalette
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text

@Composable
fun WhaleSlidingBottomBar(
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    tabsCount: Int,
    modifier: Modifier = Modifier,
    content: @Composable (index: Int, selected: Boolean) -> Unit,
) {
    val count = tabsCount.coerceAtLeast(1)
    val haptics = LocalHapticFeedback.current
    val physics = remember { WhaleDampedDrag() }
    val scope = rememberCoroutineScope()
    var dragFraction by remember { mutableFloatStateOf(Float.NaN) }
    var settled by remember { mutableIntStateOf(LiquidGlassPolicies.clampIndex(selectedIndex, count)) }
    var dragging by remember { mutableStateOf(false) }
    val pressScale by animateFloatAsState(if (dragging) physics.pressedScale else 1f, physics.pressed, label="liquid-press")
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    if (settled != selectedIndex && dragFraction.isNaN()) settled = LiquidGlassPolicies.clampIndex(selectedIndex, count)
    BoxWithConstraints(modifier.fillMaxSize().clip(RoundedCornerShape(32.dp))
        .background(GlassPalette.Surface.copy(alpha=.74f)).border(1.dp, GlassPalette.LineStrong, RoundedCornerShape(32.dp)).whaleLiquidLens()
        .pointerInput(count) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed=false)
                val unit = size.width.toFloat() / count
                var last = LiquidGlassPolicies.indexAt(down.position.x, size.width.toFloat(), count)
                onSelected(last)
                dragFraction = last.toFloat()
                dragging = true
                var pointer = down.id
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == pointer }
                        ?: event.changes.firstOrNull { it.pressed }?.also { pointer = it.id }
                        ?: break
                    if (!change.pressed) {
                        val successor = event.changes.firstOrNull { it.pressed }
                        if (successor != null) { pointer = successor.id; continue } else break
                    }
                    val x = change.position.x
                    val slot = (x / unit).toInt().coerceIn(0, count - 1)
                    if (slot != last) {
                        last = slot
                        scope.launch { physics.mutate { onSelected(slot) } }
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    val rubber = LiquidGlassPolicies.rubberBand(
                        when { x < 0f -> x; x > size.width -> x - size.width; else -> 0f }, density,
                    ) / unit
                    dragFraction = when {
                        x < 0f -> rubber
                        x > size.width -> count - 1 + rubber
                        else -> (x / unit).coerceIn(0f, (count - .0001f))
                    }
                    change.consume()
                }
                settled = last
                dragging = false
                dragFraction = Float.NaN
            }
        }) {
        val current = if (dragFraction.isNaN()) settled.toFloat() else dragFraction
        val animatedIndex by animateFloatAsState(current, physics.value, label="liquid-index")
        val scaleX by animateFloatAsState(if (dragging) 1.04f else 1f, physics.scaleX, label="liquid-scale-x")
        val scaleY by animateFloatAsState(if (dragging) 1.10f else 1f, physics.scaleY, label="liquid-scale-y")
        val targetDp = maxWidth * (animatedIndex / count) + 3.dp
        val indicatorX by animateDpAsState(targetDp, physics.velocity, label="whale-liquid-snap")
        val itemWidth = maxWidth / count
        Box(Modifier.align(Alignment.CenterStart).offset(x=indicatorX).width(itemWidth - 6.dp).padding(vertical=5.dp)
            .fillMaxSize().graphicsLayer { this.scaleX = scaleX * pressScale; this.scaleY = scaleY * pressScale }
            .clip(RoundedCornerShape(28.dp)).background(GlassPalette.bottomNavIndicatorSurface())
            .border(1.dp, GlassPalette.bottomNavIndicatorRim(), RoundedCornerShape(28.dp)))
        Row(Modifier.fillMaxSize()) {
            repeat(count) { index ->
                Box(Modifier.weight(1f).fillMaxSize(), contentAlignment=Alignment.Center) { content(index, index==selectedIndex) }
            }
        }
    }
}
