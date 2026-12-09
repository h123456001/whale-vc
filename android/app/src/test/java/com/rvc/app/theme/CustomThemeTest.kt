/* Copyright (C) 2026 WhaleVC contributors; SPDX-License-Identifier: GPL-3.0-only */
package com.rvc.app.theme

import org.junit.Assert.*
import org.junit.Test

class CustomThemeTest {
 @Test fun extractsPaletteFromPhotoPixels(){ val colors=ThemeColorPolicies.medianCut(intArrayOf(0xffff0000.toInt(),0xff0000ff.toInt(),0xff00ff00.toInt(),0xffffffff.toInt()),4); assertTrue(colors.size>=2) }
 @Test fun emptyPixelsReturnEmpty(){ assertTrue(ThemeColorPolicies.medianCut(intArrayOf()).isEmpty()) }
 @Test fun paletteCountIsCapped(){ assertTrue(ThemeColorPolicies.medianCut(IntArray(100){0xff000000.toInt() or it},2).size<=2) }
 @Test fun blurClampsLowAndHigh(){ assertEquals(0f,ThemeColorPolicies.clampBlur(-1f)); assertEquals(25f,ThemeColorPolicies.clampBlur(80f)) }
 @Test fun overlayClamps(){ assertEquals(0f,ThemeColorPolicies.clampOverlay(-2f)); assertEquals(1f,ThemeColorPolicies.clampOverlay(2f)) }
 @Test fun blackWhiteContrastIsMaximum(){ assertTrue(ThemeColorPolicies.contrast(0xff000000.toInt(),0xffffffff.toInt())>20) }
 @Test fun ensuresMinimumTextContrast(){ val fg=ThemeColorPolicies.ensureReadable(0xff777777.toInt(),0xffffffff.toInt()); assertTrue(ThemeColorPolicies.contrast(fg,0xffffffff.toInt())>=4.5) }
 @Test fun readableColorIsPreserved(){ val white=0xffffffff.toInt(); assertEquals(white,ThemeColorPolicies.ensureReadable(white,0xff000000.toInt())) }
 @Test fun explicitPresetAccentOverridesPhotoAccent(){ val photo=0xff336699.toInt(); val preset=0xffec6a4a.toInt(); assertEquals(preset,com.rvc.app.CustomThemeAccentPolicy.selectedAccent(photo,preset)); assertEquals(photo,com.rvc.app.CustomThemeAccentPolicy.selectedAccent(photo,null)) }
}
