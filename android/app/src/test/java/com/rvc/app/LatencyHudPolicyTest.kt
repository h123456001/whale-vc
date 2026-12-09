package com.rvc.app

import org.junit.Assert.*
import org.junit.Test

class LatencyHudPolicyTest {
    @Test fun stoppedEngineHasStandbyAndNoMetrics() {
        val s=LatencyHudPolicy.snapshot(false,30,20,10,100)
        assertEquals(LatencyHudPolicy.Health.IDLE,s.health); assertNull(s.measuredMs); assertNull(s.pipelineEstimateMs)
    }
    @Test fun exactlySixtyMillisecondsIsGreen() = assertEquals(LatencyHudPolicy.Health.FLOWING,LatencyHudPolicy.classify(true,60,60))
    @Test fun sixtyOneMillisecondsIsYellow() = assertEquals(LatencyHudPolicy.Health.ELEVATED,LatencyHudPolicy.classify(true,61,61))
    @Test fun exactlyOneHundredTwentyMillisecondsIsYellow() = assertEquals(LatencyHudPolicy.Health.ELEVATED,LatencyHudPolicy.classify(true,120,120))
    @Test fun overOneHundredTwentyMillisecondsIsRed() = assertEquals(LatencyHudPolicy.Health.OVERLOAD,LatencyHudPolicy.classify(true,121,121))
    @Test fun p50SuppliesMeasuredFallbackWhenBlockUnavailable() {
        val s=LatencyHudPolicy.snapshot(true,0,50,10,100)
        assertEquals(50L,s.measuredMs); assertEquals(50L,s.p50Ms); assertEquals(LatencyHudPolicy.Health.FLOWING,s.health)
    }
    @Test fun pipelineEstimateAddsHopRingAndBlock() = assertEquals(170L,LatencyHudPolicy.estimatePipelineMs(10,100,60))
    @Test fun pipelineEstimateClampsNegativeInputs() = assertEquals(5L,LatencyHudPolicy.estimatePipelineMs(-1,2,3))
    @Test fun pipelineEstimateSaturatesOnLongOverflow() = assertEquals(Long.MAX_VALUE,LatencyHudPolicy.estimatePipelineMs(Long.MAX_VALUE,1,1))
}
