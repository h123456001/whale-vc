/*
 * Copyright (C) 2026 WhaleVC contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.rvc.app.island

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rvc.app.GlassPalette
import com.rvc.app.AudioMixBus
import com.rvc.app.soundboard.SoundboardMode
import top.yukonga.miuix.kmp.basic.Text

@Composable
fun IslandConsole(onCommand: (IslandCommand) -> Unit = IslandStateBus::command) {
    val state by IslandStateBus.snapshot.collectAsState()
    val shape = RoundedCornerShape(28.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(GlassPalette.Surface.copy(alpha=.94f))
        .border(1.dp, GlassPalette.LineStrong, shape).padding(12.dp), verticalArrangement=Arrangement.spacedBy(9.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
            val dot = when { state.bypass -> Color(0xFFFFA43A); state.engineRunning -> Color(0xFF58D68D); else -> GlassPalette.Ink3 }
            Box(Modifier.padding(end=7.dp).clip(RoundedCornerShape(99.dp)).background(dot).padding(4.dp))
            Text("${state.voiceName} · ${state.statusText}", fontSize=12.sp, color=GlassPalette.Ink)
            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            Text("收起", fontSize=12.sp, color=GlassPalette.Primary, modifier=Modifier.clickable { onCommand(IslandCommand.SetExpanded(false)) }.padding(5.dp))
        }
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            ActionPill(if(state.engineRunning) "停止变声" else "启动变声") { onCommand(IslandCommand.ToggleEngine) }
            ActionPill(if(state.bypass) "恢复变声" else "原声保命") { onCommand(IslandCommand.ToggleBypass) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            state.voiceRoles.forEach { (id, name) -> ActionPill(name) { onCommand(IslandCommand.SelectVoice(id)) } }
        }
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            repeat(4) { i ->
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                        .background(GlassPalette.wellBackground())
                        .combinedClickable(
                            onClick = { AudioMixBus.soundboard.play(i, SoundboardMode.OVERLAY) },
                            onLongClick = { AudioMixBus.soundboard.play(i, SoundboardMode.DUCK) },
                        ).padding(vertical=9.dp),
                    contentAlignment=Alignment.Center,
                ) {
                    Text("音效 ${i+1}", fontSize=10.sp, color=GlassPalette.Ink)
                }
            }
        }
    }
}

@Composable
fun IslandCollapsedCapsule(onCommand: (IslandCommand) -> Unit = IslandStateBus::command) {
    val state by IslandStateBus.snapshot.collectAsState()
    val shape = RoundedCornerShape(30.dp)
    Row(Modifier.clip(shape).background(GlassPalette.Surface.copy(alpha=.93f)).border(1.dp, GlassPalette.LineStrong, shape)
        .clickable { onCommand(IslandCommand.TriggerToggle(IslandTriggerSource.TOUCH)) }.padding(horizontal=14.dp, vertical=9.dp), verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(7.dp)) {
        val dot = when { state.bypass -> Color(0xFFFFA43A); state.engineRunning -> Color(0xFF58D68D); else -> GlassPalette.Ink3 }
        Box(Modifier.clip(RoundedCornerShape(99.dp)).background(dot).padding(4.dp))
        Text(state.voiceName.take(8), fontSize=12.sp, color=GlassPalette.Ink)
        Text("〰", fontSize=12.sp, color=GlassPalette.Primary)
    }
}

@Composable private fun ActionPill(label: String, onClick: () -> Unit) {
    Text(label, fontSize=11.sp, color=GlassPalette.Ink, modifier=Modifier.clip(RoundedCornerShape(18.dp))
        .background(GlassPalette.wellBackground()).clickable(onClick=onClick).padding(horizontal=10.dp, vertical=7.dp))
}
