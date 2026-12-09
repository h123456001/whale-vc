/* Copyright (C) 2026 WhaleVC contributors; SPDX-License-Identifier: GPL-3.0-only */
package com.rvc.app.vinyl

import org.junit.Assert.*
import org.junit.Test

class VinylPoliciesTest {
 @Test fun fadeStartsAtUnity(){assertEquals(1f,VinylPolicies.loopFadeGain(960,960),0f)}
 @Test fun fadeEndsNearZeroAtSeam(){assertEquals(1f/960f,VinylPolicies.loopFadeGain(1,960),1e-8f)}
 @Test fun outsideFadeWindowIsUnity(){assertEquals(1f,VinylPolicies.loopFadeGain(961,960),0f)}
 @Test fun zeroFadeIsSafe(){assertEquals(1f,VinylPolicies.loopFadeGain(0,0),0f)}
 @Test fun seekWithinKnownDurationPasses(){assertEquals(500L,VinylPolicies.seekTargetMs(500,1000))}
 @Test fun seekClampsAtKnownDuration(){assertEquals(1000L,VinylPolicies.seekTargetMs(2000,1000))}
 @Test fun unknownDurationDoesNotClampToZero(){assertEquals(345L,VinylPolicies.seekTargetMs(345,0))}
 @Test fun unknownDurationNegativeSeekIsZero(){assertEquals(0L,VinylPolicies.seekTargetMs(-2,0))}
 @Test fun ringIsExactlyOneMib(){assertEquals(1_048_576,VinylPolicies.spscCapacitySamples()*4)}
 @Test fun spscRingRoundTrip(){val r=SpscFloatRing(8);assertEquals(4,r.write(floatArrayOf(1f,2f,3f,4f)));val d=FloatArray(4);assertEquals(4,r.read(d));assertArrayEquals(floatArrayOf(1f,2f,3f,4f),d,0f)}
 @Test fun spscRingWrapsAcrossEnd(){val r=SpscFloatRing(4);r.write(floatArrayOf(1f,2f,3f));val a=FloatArray(2);r.read(a);r.write(floatArrayOf(4f,5f,6f));val b=FloatArray(4);assertEquals(4,r.read(b));assertArrayEquals(floatArrayOf(3f,4f,5f,6f),b,0f)}
 @Test fun spscFullRingRefusesOverwrite(){val r=SpscFloatRing(2);assertEquals(2,r.write(floatArrayOf(1f,2f,3f)));assertEquals(2,r.bufferedSamples())}
 @Test fun spscResetEmptiesRing(){val r=SpscFloatRing(8);r.write(floatArrayOf(1f,2f));r.reset();assertEquals(0,r.bufferedSamples())}
}
