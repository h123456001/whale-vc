/*
 * Copyright (C) 2026 WhaleVC contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.rvc.app.hotkey

/** Pure decision machine; adapters translate Android key codes/actions to these inputs. */
class VolumeKeyStateMachine(private val doubleTapMs: Long=350, private val longPressMs: Long=500) {
    enum class Key { VOLUME_UP, VOLUME_DOWN }
    enum class Action { DOWN, UP }
    sealed interface Command { data object ToggleExpand:Command; data object ToggleBypass:Command }
    data class Result(val consume:Boolean, val command:Command?=null)
    private var downAt=Long.MIN_VALUE
    private var previousDownTap=Long.MIN_VALUE
    private var longTriggered=false
    private var consumeCurrentUp=false
    fun onEvent(key:Key, action:Action, eventTimeMs:Long):Result {
        if(key==Key.VOLUME_UP) return Result(false)
        return when(action) {
            Action.DOWN -> {
                if (downAt != Long.MIN_VALUE) return Result(longTriggered || consumeCurrentUp)
                downAt=eventTimeMs; longTriggered=false; consumeCurrentUp=false
                if(previousDownTap!=Long.MIN_VALUE && eventTimeMs-previousDownTap in 0..doubleTapMs) {
                    previousDownTap=Long.MIN_VALUE; consumeCurrentUp=true; Result(true,Command.ToggleExpand)
                } else Result(false)
            }
            Action.UP -> {
                val held=if(downAt==Long.MIN_VALUE) 0 else eventTimeMs-downAt
                when {
                    longTriggered || held>=longPressMs -> { longTriggered=false; downAt=Long.MIN_VALUE; previousDownTap=Long.MIN_VALUE; Result(true) }
                    consumeCurrentUp -> { consumeCurrentUp=false; downAt=Long.MIN_VALUE; Result(true) }
                    else -> { previousDownTap=eventTimeMs; downAt=Long.MIN_VALUE; Result(false) }
                }
            }
        }
    }
    fun onLongPress(nowMs:Long):Result {
        if(downAt==Long.MIN_VALUE || nowMs-downAt<longPressMs || longTriggered) return Result(false)
        longTriggered=true; consumeCurrentUp=true; previousDownTap=Long.MIN_VALUE
        return Result(true,Command.ToggleBypass)
    }
}
