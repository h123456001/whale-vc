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
    private var activeDownKey:Key?=null
    private var previousDownTap=Long.MIN_VALUE
    private var longTriggered=false
    private var consumeCurrentUp=false
    @Synchronized fun onEvent(key:Key, action:Action, eventTimeMs:Long):Result {
        if(key==Key.VOLUME_UP) return Result(false)
        return when(action) {
            Action.DOWN -> {
                if (downAt != Long.MIN_VALUE) return Result(longTriggered || consumeCurrentUp)
                downAt=eventTimeMs; activeDownKey=key; longTriggered=false; consumeCurrentUp=false
                if(previousDownTap!=Long.MIN_VALUE && eventTimeMs-previousDownTap in 0..doubleTapMs) {
                    previousDownTap=Long.MIN_VALUE; consumeCurrentUp=true; Result(true,Command.ToggleExpand)
                } else Result(false)
            }
            Action.UP -> {
                if(activeDownKey!=key || downAt==Long.MIN_VALUE) return Result(false)
                val held=eventTimeMs-downAt
                when {
                    longTriggered || held>=longPressMs -> { resetActiveDown(); previousDownTap=Long.MIN_VALUE; Result(true) }
                    consumeCurrentUp -> { resetActiveDown(); Result(true) }
                    else -> { previousDownTap=eventTimeMs; resetActiveDown(); Result(false) }
                }
            }
        }
    }
    @Synchronized fun onLongPress(nowMs:Long):Result {
        if(downAt==Long.MIN_VALUE || activeDownKey!=Key.VOLUME_DOWN || nowMs-downAt<longPressMs || longTriggered || consumeCurrentUp) return Result(false)
        longTriggered=true; consumeCurrentUp=true; previousDownTap=Long.MIN_VALUE
        return Result(true,Command.ToggleBypass)
    }
    @Synchronized fun reset() {
        downAt=Long.MIN_VALUE; activeDownKey=null; previousDownTap=Long.MIN_VALUE; longTriggered=false; consumeCurrentUp=false
    }
    @Synchronized fun isDown():Boolean=downAt!=Long.MIN_VALUE
    @Synchronized fun shouldScheduleLongPress(wasDown:Boolean,key:Key,action:Action,result:Result):Boolean =
        !wasDown && key==Key.VOLUME_DOWN && action==Action.DOWN && downAt!=Long.MIN_VALUE && result.command==null
    private fun resetActiveDown(){downAt=Long.MIN_VALUE;activeDownKey=null}
}
