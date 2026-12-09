/* Copyright (C) 2026 WhaleVC contributors; SPDX-License-Identifier: GPL-3.0-only */
package com.rvc.app.vinyl

/** Pure playback math, kept JVM-testable and shared with the streaming engine. */
internal object VinylPolicies {
    fun loopFadeGain(samplesBeforeEnd:Long, fadeSamples:Int):Float {
        if(fadeSamples<=0 || samplesBeforeEnd>=fadeSamples.toLong())return 1f
        if(samplesBeforeEnd<=0L)return 0f
        return (samplesBeforeEnd.toFloat()/fadeSamples).coerceIn(0f,1f)
    }
    fun seekTargetMs(requested:Long,durationMs:Long):Long=if(durationMs>0)requested.coerceIn(0L,durationMs) else requested.coerceAtLeast(0L)
    fun spscCapacitySamples()=1 shl 18
}
