package com.rvc.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OboeOutputPolicyTest {
    @Test fun experimentIsDisabledByDefault() {
        assertFalse(OboeOutputPolicy.shouldAttempt(false, apiLevel = 35, aecAvailable = true))
    }

    @Test fun apiBelowAAudioMinimumRetainsAudioTrack() {
        assertFalse(OboeOutputPolicy.shouldAttempt(true, apiLevel = 25, aecAvailable = true))
    }

    @Test fun missingEchoCancelerRetainsAudioTrack() {
        assertFalse(OboeOutputPolicy.shouldAttempt(true, apiLevel = 35, aecAvailable = false))
    }

    @Test fun requestedSupportedPathMayAttemptOboe() {
        assertTrue(OboeOutputPolicy.shouldAttempt(true, apiLevel = 26, aecAvailable = true))
    }

    @Test fun streamMustStartAndEchoControlMustBeActive() {
        assertTrue(OboeOutputPolicy.shouldUseOboe(available = true, started = true, echoControlActive = true))
        assertFalse(OboeOutputPolicy.shouldUseOboe(available = false, started = true, echoControlActive = true))
        assertFalse(OboeOutputPolicy.shouldUseOboe(available = true, started = false, echoControlActive = true))
        assertFalse(OboeOutputPolicy.shouldUseOboe(available = true, started = true, echoControlActive = false))
    }

    @Test fun fullWriteOnRunningStreamDoesNotFallback() {
        assertFalse(OboeOutputPolicy.shouldFallbackToAudioTrack(960, 960, oboeRunning = true))
    }

    @Test fun stoppedStreamFallsBackEvenAfterFullWrite() {
        assertTrue(OboeOutputPolicy.shouldFallbackToAudioTrack(960, 960, oboeRunning = false))
    }

    @Test fun partialOrInvalidWriteFallsBack() {
        assertTrue(OboeOutputPolicy.shouldFallbackToAudioTrack(960, 959, oboeRunning = true))
        assertTrue(OboeOutputPolicy.shouldFallbackToAudioTrack(960, 0, oboeRunning = true))
        assertTrue(OboeOutputPolicy.shouldFallbackToAudioTrack(960, 961, oboeRunning = true))
    }
}