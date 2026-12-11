/* Copyright (C) 2026 WhaleVC contributors; SPDX-License-Identifier: GPL-3.0-only */
package com.rvc.app.nativeengine

import org.junit.Assert.*
import org.junit.Test

class AdpfHintPolicyNativeFeatureTest {
    @Test fun api30IsBelowPerformanceHintSupportBoundary() {
        assertFalse(AdpfHint.isSupported(30))
    }

    @Test fun api31IsFirstSupportedPerformanceHintLevel() {
        assertTrue(AdpfHint.isSupported(31))
    }

    @Test fun newerApiLevelsRemainSupported() {
        assertTrue(AdpfHint.isSupported(35))
    }

    @Test fun unsupportedSessionCreationDoesNotCallAdapter() {
        var calls = 0
        assertNull(AdpfHint.createSessionIfSupported(30) { calls++; "session" })
        assertEquals(0, calls)
    }

    @Test fun supportedSessionCreationReturnsAdapterSession() {
        val session = Any()
        assertSame(session, AdpfHint.createSessionIfSupported(31) { session })
    }

    @Test fun supportedSessionCreationAllowsNoSessionResult() {
        assertNull(AdpfHint.createSessionIfSupported(31) { null })
    }

    @Test fun sessionAdapterExceptionIsConvertedToNoSession() {
        assertNull(AdpfHint.createSessionIfSupported(33) { error("adapter failed") })
    }

    @Test fun durationReportRejectsUnsupportedApiAndSkipsCallback() {
        var calls = 0
        assertFalse(AdpfHint.reportActualWorkDuration(30, 10L, 20L) { calls++ })
        assertEquals(0, calls)
    }

    @Test fun durationReportRejectsNegativeStartAndNonIncreasingTime() {
        assertFalse(AdpfHint.reportActualWorkDuration(31, -1L, 10L) {})
        assertFalse(AdpfHint.reportActualWorkDuration(31, 10L, 10L) {})
        assertFalse(AdpfHint.reportActualWorkDuration(31, 11L, 10L) {})
    }

    @Test fun durationReportPassesMeasuredElapsedNanoseconds() {
        var measured = -1L
        assertTrue(AdpfHint.reportActualWorkDuration(31, 120L, 540L) { measured = it })
        assertEquals(420L, measured)
    }

    @Test fun durationReportReturnsFalseWhenAdapterThrows() {
        assertFalse(AdpfHint.reportActualWorkDuration(31, 0L, 1L) { error("report failed") })
    }

    @Test fun playbackTargetMatchesTwentyMillisecondQuantum() {
        assertEquals(20_000_000L, AdpfHint.PLAYBACK_TARGET_NANOS)
    }
}
