/* Copyright (C) 2026 WhaleVC contributors; SPDX-License-Identifier: GPL-3.0-only */
package com.rvc.app.ui.liquid

import org.junit.Assert.*
import org.junit.Test

class LiquidGlassPoliciesTest {
 @Test fun clampsAndMapsTabs(){ assertEquals(0,LiquidGlassPolicies.clampIndex(-4)); assertEquals(4,LiquidGlassPolicies.clampIndex(9)); assertEquals(2,LiquidGlassPolicies.indexAt(50f,100f)); assertEquals(4,LiquidGlassPolicies.indexAt(99f,100f)) }
 @Test fun boundariesMapEverySlot(){ for(i in 0..4) assertEquals(i,LiquidGlassPolicies.indexAt((i+.5f)*100f,500f)) }
 @Test fun invalidWidthMapsToFirst(){ assertEquals(0,LiquidGlassPolicies.indexAt(4f,0f)) }
 @Test fun rubberBandIsBoundedAndSigned(){ assertTrue(LiquidGlassPolicies.rubberBand(10000f,2f)<=8f); assertTrue(LiquidGlassPolicies.rubberBand(-10f,1f)<0f) }
 @Test fun springParametersAreFive(){ assertEquals(5,LiquidGlassPolicies.springTargets().size); assertEquals(1000f,LiquidGlassPolicies.springTargets()[0].stiffness) }
 @Test fun pressedScaleIsKnown(){ assertEquals(78f/56f,LiquidGlassPolicies.PRESSED_SCALE,0f) }
}
