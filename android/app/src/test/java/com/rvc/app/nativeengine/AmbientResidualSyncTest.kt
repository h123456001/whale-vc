/* Copyright (C) 2026 WhaleVC contributors; SPDX-License-Identifier: GPL-3.0-only */
package com.rvc.app.nativeengine

import org.junit.Assert.*
import org.junit.Test

class AmbientResidualSyncTest {
 @Test fun zeroLengthInputIsSafe(){val a=AmbientResidualSync();a.capturePair(FloatArray(0),0,FloatArray(0),0)}
 @Test fun mZeroTailIsBufferedAndPaired(){val a=AmbientResidualSync();a.capturePair(FloatArray(100){.2f},100,FloatArray(0),0);assertEquals(100 to 0,a.pendingLengths());a.capturePair(FloatArray(380){.2f},380,FloatArray(480),480);assertEquals(0 to 0,a.pendingLengths())}
 @Test fun residualEqualsRawMinusDenoised(){val a=AmbientResidualSync();a.percent=.25f;a.capturePair(FloatArray(480){.5f},480,FloatArray(480){.25f},480);val b=FloatArray(64);a.mixInPlace(b,64,0);assertTrue(b.all{kotlin.math.abs(it-.0625f)<1e-6f})}
 @Test fun mixingOffIsExactNoOp(){val a=AmbientResidualSync();a.capturePair(FloatArray(960){.5f},960,FloatArray(960),960);val b=FloatArray(200){.1f};a.mixInPlace(b,200,0);assertArrayEquals(FloatArray(200){.1f},b,0f)}
 @Test fun mixGainClampsToThirtyPercent(){val a=AmbientResidualSync();a.percent=2f;assertEquals(.3f,a.percent,0f)}
 @Test fun lagReadUsesBlockLengthOffset(){val a=AmbientResidualSync();a.percent=1f;val r=FloatArray(960){it/1000f};a.capturePair(r,960,FloatArray(960),960);val b=FloatArray(100);a.mixInPlace(b,100,2);assertEquals(r[860]*.3f,b[0],1e-4f)}
 @Test fun resetClearsPendingTail(){val a=AmbientResidualSync();a.capturePair(FloatArray(10){1f},10,FloatArray(0),0);a.reset();assertEquals(0 to 0,a.pendingLengths())}
 @Test fun resetClearsResidualSamples(){val a=AmbientResidualSync();a.percent=1f;a.capturePair(FloatArray(960){.4f},960,FloatArray(960),960);a.reset();val b=FloatArray(32);a.mixInPlace(b,32,0);assertArrayEquals(FloatArray(32),b,0f)}
 @Test fun emptyPlaybackBufferIsSafe(){val a=AmbientResidualSync();a.percent=.2f;a.mixInPlace(FloatArray(0),0,20)}
}
