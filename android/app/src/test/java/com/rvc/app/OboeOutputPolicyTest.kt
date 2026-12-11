package com.rvc.app

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OboeOutputPolicyTest {
    @Test fun stoppedOboeAtPlaybackStartSelectsAndStartsAudioTrackFallback() {
        assertTrue(OboeOutputPolicy.shouldStartAudioTrackAtPlaybackStart(oboeSelected = true, oboeRunning = false))
        assertFalse(OboeOutputPolicy.shouldStartAudioTrackAtPlaybackStart(oboeSelected = true, oboeRunning = true))
        assertFalse(OboeOutputPolicy.shouldStartAudioTrackAtPlaybackStart(oboeSelected = false, oboeRunning = false))
    }

    @Test fun oboeLocalGainCopyDoesNotChangeVirtualMicSourceSamples() {
        val source = floatArrayOf(0.8f, -0.4f, 0.2f)
        val original = source.copyOf()
        val local = FloatArray(source.size)
        OboeOutputPolicy.copyWithLocalGain(source, local, 0.25f)
        assertArrayEquals(floatArrayOf(0.2f, -0.1f, 0.05f), local, 1e-6f)
        assertArrayEquals(original, source, 0f)
    }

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