/*
 * Copyright (C) 2026 WhaleVC contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.rvc.app.ui.liquid

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.MutatePriority
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException

/** Five tuned physical channels used by the draggable capsule. */
internal class WhaleDampedDrag {
    val value: AnimationSpec<Float> = spring(dampingRatio = 1f, stiffness = 1000f, visibilityThreshold = .001f)
    val velocity: AnimationSpec<androidx.compose.ui.unit.Dp> = spring(dampingRatio = .5f, stiffness = 300f, visibilityThreshold = .01.dp)
    val pressed: AnimationSpec<Float> = spring(dampingRatio = 1f, stiffness = 1000f, visibilityThreshold = .001f)
    val scaleX: AnimationSpec<Float> = spring(dampingRatio = .6f, stiffness = 250f, visibilityThreshold = .001f)
    val scaleY: AnimationSpec<Float> = spring(dampingRatio = .7f, stiffness = 250f, visibilityThreshold = .001f)
    val pressedScale = 78f / 56f
    private val mutex = MutatorMutex()
    suspend fun <T> mutate(onDragCancel: () -> Unit = {}, block: suspend () -> T): T = try {
        mutex.mutate(MutatePriority.UserInput) { block() }
    } catch (e: CancellationException) {
        onDragCancel()
        throw e
    }
}
