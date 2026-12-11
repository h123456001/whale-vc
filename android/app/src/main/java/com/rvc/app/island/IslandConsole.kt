/*
 * Copyright (C) 2026 WhaleVC contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.rvc.app.island

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rvc.app.GlassPalette
import com.rvc.app.AudioMixBus
import com.rvc.app.soundboard.SoundboardMode
import top.yukonga.miuix.kmp.basic.Text

@Composable
fun IslandConsole(onCommand: (IslandCommand) -> Unit = IslandStateBus::command) {
    val state by IslandStateBus.snapshot.collectAsState()
    val haptics = LocalHapticFeedback.current
    val light = GlassPalette.themeMode == "light"
    val shape = RoundedCornerShape(28.dp)
    val surface = if (light) Color(0xEDF9FAFD) else Color(0xE912151C)
    val rim = if (light) Color.Black.copy(alpha = .10f) else Color.White.copy(alpha = .20f)
    val primaryInk = if (light) GlassPalette.Primary else GlassPalette.Primary.copy(alpha = .96f)
    Column(
        Modifier.fillMaxWidth().statusBarsPadding().padding(top = 6.dp).clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        if (light) Color.White.copy(alpha = .98f) else Color(0xF21B1F29),
                        surface,
                        if (light) Color(0xEAF0F2F7) else Color(0xE90E1117),
                    ),
                ),
            )
            .border(1.dp, rim, shape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val dot = when { state.bypass -> Color(0xFFFFA43A); state.engineRunning -> Color(0xFF58D68D); else -> GlassPalette.Ink3 }
            Box(Modifier.padding(end=7.dp).clip(RoundedCornerShape(99.dp)).background(dot).padding(4.dp))
            Text(
                "${state.voiceName} · ${state.statusText}",
                fontSize = 12.sp,
                color = GlassPalette.Ink,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text("收起", fontSize = 12.sp, color = primaryInk, maxLines = 1, softWrap = false,
                modifier = Modifier.clickable { onCommand(IslandCommand.SetExpanded(false)) }.padding(5.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ActionPill(if (state.engineRunning) "停止变声" else "启动变声") { onCommand(IslandCommand.ToggleEngine) }
            ActionPill(if (state.bypass) "恢复变声" else "原声保命") { onCommand(IslandCommand.ToggleBypass) }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ActionPill("🎧 耳返监听：${if (state.earbackEnabled) "开" else "关"}", selected = state.earbackEnabled) {
                onCommand(IslandCommand.SetEarbackEnabled(!state.earbackEnabled))
            }
        }
        if (state.voiceRoles.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                state.voiceRoles.forEach { (id, name) ->
                    val selected = id == state.voiceName || name == state.voiceName
                    ActionPill(name, selected = selected) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onCommand(IslandCommand.SelectVoice(id))
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(4) { i ->
                val effectShape = RoundedCornerShape(12.dp)
                val effectFill = if (light) Color.White.copy(alpha = .66f) else Color.White.copy(alpha = .08f)
                val effectRim = if (light) Color.Black.copy(alpha = .08f) else Color.White.copy(alpha = .14f)
                Box(
                    Modifier.weight(1f).clip(effectShape)
                        .background(effectFill)
                        .border(.8.dp, effectRim, effectShape)
                        .combinedClickable(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                AudioMixBus.soundboard.play(i, SoundboardMode.OVERLAY)
                            },
                            onLongClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                AudioMixBus.soundboard.play(i, SoundboardMode.DUCK)
                            },
                        ).padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("音效 ${i+1}", fontSize = 10.sp, color = GlassPalette.Ink, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
fun IslandCollapsedCapsule(
    onCommand: (IslandCommand) -> Unit = IslandStateBus::command,
    microDot: Boolean = false,
    onDragStart: () -> Unit = {},
    onDrag: (Float, Float) -> Unit = { _, _ -> },
    onDragEnd: () -> Unit = {},
) {
    val state by IslandStateBus.snapshot.collectAsState()
    val shape = RoundedCornerShape(30.dp)
    val touchSlop = LocalViewConfiguration.current.touchSlop
    var lastInteraction by remember { mutableLongStateOf(android.os.SystemClock.uptimeMillis()) }
    var autoFaded by remember { mutableStateOf(false) }
    LaunchedEffect(microDot, lastInteraction, state.voiceName, state.statusText, state.engineRunning, state.bypass, state.expanded) {
        autoFaded = false
        if (!microDot && !state.expanded) {
            kotlinx.coroutines.delay(IslandRestingAlphaPolicy.IDLE_DELAY_MS)
            if (android.os.SystemClock.uptimeMillis() - lastInteraction >= IslandRestingAlphaPolicy.IDLE_DELAY_MS) autoFaded = true
        }
    }
    val restingAlpha by animateFloatAsState(
        targetValue = IslandRestingAlphaPolicy.targetAlpha(state.expanded, microDot, if (autoFaded) IslandRestingAlphaPolicy.IDLE_DELAY_MS else 0L),
        animationSpec = tween(durationMillis = 220),
        label = "island-resting-alpha",
    )
    Row(
        Modifier.clip(shape)
            .graphicsLayer { alpha = restingAlpha }
            .background(Color(0xF00E1015))
            .border(1.dp, Color.White.copy(alpha = .18f), shape)
            .pointerInput(state.triggerMode, microDot, touchSlop) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    lastInteraction = android.os.SystemClock.uptimeMillis()
                    autoFaded = false
                    var dragging = false
                    var pointerId = down.id
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId }
                            ?: event.changes.firstOrNull { it.pressed }?.also { pointerId = it.id }
                            ?: break
                        if (!change.pressed) {
                            lastInteraction = android.os.SystemClock.uptimeMillis()
                            autoFaded = false
                            if (dragging) onDragEnd()
                            else if (!microDot && IslandTriggerPolicy.acceptsTouch(state.triggerMode)) {
                                onCommand(IslandCommand.TriggerToggle(IslandTriggerSource.TOUCH))
                            }
                            break
                        }
                        if (change.pressed) {
                            lastInteraction = android.os.SystemClock.uptimeMillis()
                            autoFaded = false
                        }
                        val dx = change.position.x - down.position.x
                        val dy = change.position.y - down.position.y
                        if (!dragging && kotlin.math.hypot(dx, dy) > touchSlop) {
                            dragging = true
                            onDragStart()
                        }
                        if (dragging) {
                            onDrag(dx, dy)
                            change.consume()
                        }
                    }
                }
            }
            .padding(horizontal = if (microDot) 0.dp else 14.dp, vertical = if (microDot) 0.dp else 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        if (microDot) {
            val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "island-micro-dot")
            val alpha by transition.animateFloat(
                initialValue = .55f, targetValue = 1f,
                animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                    animation = androidx.compose.animation.core.tween(900),
                    repeatMode = androidx.compose.animation.core.RepeatMode.Reverse,
                ), label = "island-micro-dot-alpha",
            )
            Box(Modifier.size(8.dp).clip(RoundedCornerShape(99.dp)).background(Color.White.copy(alpha = alpha)))
        } else {
            val dot = when { state.bypass -> Color(0xFFFFA43A); state.engineRunning -> Color(0xFF58D68D); else -> Color.White.copy(alpha = .82f) }
            Box(Modifier.padding(start=12.dp).clip(RoundedCornerShape(99.dp)).background(dot).padding(4.dp))
            Text(state.voiceName.take(8), fontSize=12.sp, color=Color.White)
            Text("〰", fontSize=12.sp, color=GlassPalette.Primary)
            androidx.compose.foundation.layout.Spacer(Modifier.size(width = 1.dp, height = 1.dp))
        }
    }
}

@Composable private fun ActionPill(label: String, selected: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val light = GlassPalette.themeMode == "light"
    val fill = if (selected) GlassPalette.Primary.copy(alpha = if (light) .15f else .24f)
        else if (light) Color.White.copy(alpha = .62f) else Color.White.copy(alpha = .08f)
    val rim = if (selected) GlassPalette.Primary else if (light) Color.Black.copy(alpha = .08f) else Color.White.copy(alpha = .13f)
    Text(
        label,
        fontSize = 11.sp,
        color = if (selected) GlassPalette.Primary else GlassPalette.Ink,
        modifier = Modifier.clip(shape).background(fill).border(if (selected) 1.dp else .8.dp, rim, shape)
            .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 7.dp),
        maxLines = 1,
        softWrap = false,
    )
}
