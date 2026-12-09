/* Copyright (C) 2026 WhaleVC contributors; SPDX-License-Identifier: GPL-3.0-only */
package com.rvc.app.hotkey

import org.junit.Assert.*
import org.junit.Test

class IslandAndHotkeyTest {
 @Test fun volumeUpAlwaysPassesThrough(){ assertFalse(VolumeKeyStateMachine().onEvent(VolumeKeyStateMachine.Key.VOLUME_UP,VolumeKeyStateMachine.Action.DOWN,0).consume) }
 @Test fun firstShortVolumeDownPassesThrough(){ val m=VolumeKeyStateMachine(); assertFalse(m.onEvent(VolumeKeyStateMachine.Key.VOLUME_DOWN,VolumeKeyStateMachine.Action.DOWN,10).consume); assertFalse(m.onEvent(VolumeKeyStateMachine.Key.VOLUME_DOWN,VolumeKeyStateMachine.Action.UP,80).consume) }
 @Test fun secondDownWithin350TriggersExpand(){ val m=VolumeKeyStateMachine(); m.onEvent(VolumeKeyStateMachine.Key.VOLUME_DOWN,VolumeKeyStateMachine.Action.DOWN,10); m.onEvent(VolumeKeyStateMachine.Key.VOLUME_DOWN,VolumeKeyStateMachine.Action.UP,30); val r=m.onEvent(VolumeKeyStateMachine.Key.VOLUME_DOWN,VolumeKeyStateMachine.Action.DOWN,300); assertTrue(r.consume); assertEquals(VolumeKeyStateMachine.Command.ToggleExpand,r.command) }
 @Test fun doubleTapUpConsumed(){ val m=VolumeKeyStateMachine(); m.onEvent(VolumeKeyStateMachine.Key.VOLUME_DOWN,VolumeKeyStateMachine.Action.DOWN,0); m.onEvent(VolumeKeyStateMachine.Key.VOLUME_DOWN,VolumeKeyStateMachine.Action.UP,10); m.onEvent(VolumeKeyStateMachine.Key.VOLUME_DOWN,VolumeKeyStateMachine.Action.DOWN,100); assertTrue(m.onEvent(VolumeKeyStateMachine.Key.VOLUME_DOWN,VolumeKeyStateMachine.Action.UP,110).consume) }
 @Test fun doubleTapAfterWindowDoesNotTrigger(){ val m=VolumeKeyStateMachine(); m.onEvent(VolumeKeyStateMachine.Key.VOLUME_DOWN,VolumeKeyStateMachine.Action.DOWN,0); m.onEvent(VolumeKeyStateMachine.Key.VOLUME_DOWN,VolumeKeyStateMachine.Action.UP,10); val r=m.onEvent(VolumeKeyStateMachine.Key.VOLUME_DOWN,VolumeKeyStateMachine.Action.DOWN,361); assertFalse(r.consume); assertNull(r.command) }
 @Test fun longPressEmitsBypassAndConsumes(){ val m=VolumeKeyStateMachine(); m.onEvent(VolumeKeyStateMachine.Key.VOLUME_DOWN,VolumeKeyStateMachine.Action.DOWN,10); val r=m.onLongPress(510); assertTrue(r.consume); assertEquals(VolumeKeyStateMachine.Command.ToggleBypass,r.command) }
 @Test fun longPressUpConsumed(){ val m=VolumeKeyStateMachine(); m.onEvent(VolumeKeyStateMachine.Key.VOLUME_DOWN,VolumeKeyStateMachine.Action.DOWN,10); m.onLongPress(510); assertTrue(m.onEvent(VolumeKeyStateMachine.Key.VOLUME_DOWN,VolumeKeyStateMachine.Action.UP,520).consume) }
 @Test fun thresholdLongUpConsumes(){ val m=VolumeKeyStateMachine(); m.onEvent(VolumeKeyStateMachine.Key.VOLUME_DOWN,VolumeKeyStateMachine.Action.DOWN,0); assertTrue(m.onEvent(VolumeKeyStateMachine.Key.VOLUME_DOWN,VolumeKeyStateMachine.Action.UP,500).consume) }
 @Test fun busCommandTypesAreDistinct(){ assertNotEquals(VolumeKeyStateMachine.Command.ToggleExpand,VolumeKeyStateMachine.Command.ToggleBypass) }
}
