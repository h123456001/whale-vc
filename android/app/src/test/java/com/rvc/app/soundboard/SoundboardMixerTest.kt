/* Copyright (C) 2026 WhaleVC contributors; SPDX-License-Identifier: GPL-3.0-only */
package com.rvc.app.soundboard

import org.junit.Assert.*
import org.junit.Test

class SoundboardMixerTest {
 @Test fun overlayAddsSamples(){val m=SoundboardMixer();m.install(0,FloatArray(1200){.3f});m.play(0);val b=FloatArray(1000){.1f};m.mixInPlace(b);assertTrue(b.last()>.35f)}
 @Test fun overlayClipStopsAfterPcmEnds(){val m=SoundboardMixer();m.install(0,floatArrayOf(.4f));m.play(0);m.mixInPlace(FloatArray(8));assertEquals(0,m.activeCount())}
 @Test fun duckFadeBeginsAtFullVoiceAndEndsAtTenPercent(){val m=SoundboardMixer();m.install(0,FloatArray(2000));m.play(0,SoundboardMode.DUCK);val b=FloatArray(960){1f};m.mixInPlace(b);assertTrue(b.first()>.99f);assertEquals(.1f,b.last(),.01f)}
 @Test fun duckStopReturnsVoiceToUnity(){val m=SoundboardMixer();m.install(0,FloatArray(3000));m.play(0,SoundboardMode.DUCK);m.mixInPlace(FloatArray(960){1f});m.stop(0);val b=FloatArray(1200){1f};m.mixInPlace(b);assertEquals(1f,b.last(),.01f)}
 @Test fun slotLoopRepeatsWithIntCursor(){val m=SoundboardMixer();m.install(0,floatArrayOf(.3f,-.3f));m.play(0,loop=true);val b=FloatArray(2500);m.mixInPlace(b);assertTrue(b.any{it>.2f});assertTrue(b.any{it<-.2f})}
 @Test fun volumeIsClamped(){val m=SoundboardMixer();m.install(0,floatArrayOf(1f),7f);m.play(0);val b=FloatArray(1);m.mixInPlace(b);assertTrue(b[0]<=1f)}
 @Test fun stopAllRequestsFadeOutForActiveSlots(){val m=SoundboardMixer();m.install(0,FloatArray(2000){.4f});m.install(1,FloatArray(2000){.4f});m.play(0);m.play(1);m.stopAll();val b=FloatArray(1000);m.mixInPlace(b);assertEquals(0,m.activeCount())}
 @Test fun limiterBoundsFullScaleAndIsFinite(){val b=floatArrayOf(-100f,-1f,0f,1f,100f);BgmSoftLimiter.limitInPlace(b);assertTrue(b.all{it.isFinite()&&kotlin.math.abs(it)<=.95f})}
 @Test fun limiterIsOddSymmetric(){val b=floatArrayOf(-.7f,.7f);BgmSoftLimiter.limitInPlace(b);assertEquals(b[0],-b[1],1e-6f)}
 @Test fun mixerLengthParameterLeavesTailUntouched(){val m=SoundboardMixer();m.install(0,FloatArray(8){.2f});m.play(0);val b=FloatArray(4);m.mixInPlace(b,2);assertEquals(0f,b[3],0f)}
}
