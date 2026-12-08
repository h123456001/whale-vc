package com.rvc.app.inject

import org.junit.Assert.*
import org.junit.Test

class LivePushParcelPolicyTest {
    @Test fun acceptsValidEvenMonoS16PayloadWithinBinderChunkLimit() {
        assertTrue(LivePushParcelPolicy.validPayload(4, 8))
        assertTrue(LivePushParcelPolicy.validPayload(256 * 1024, 256 * 1024 + 4))
    }
    @Test fun rejectsMissingNegativeOversizedOddAndTruncatedPayloads() {
        assertFalse(LivePushParcelPolicy.validPayload(0, 3))
        assertFalse(LivePushParcelPolicy.validPayload(-1, 8))
        assertFalse(LivePushParcelPolicy.validPayload(256 * 1024 + 2, 256 * 1024 + 6))
        assertFalse(LivePushParcelPolicy.validPayload(3, 7))
        assertFalse(LivePushParcelPolicy.validPayload(10, 13))
    }
    @Test fun callerMustBeRegisteredAppOrShellOrRoot() {
        assertTrue(LivePushParcelPolicy.allowedCaller(10001, 10001))
        assertTrue(LivePushParcelPolicy.allowedCaller(2000, 10001))
        assertTrue(LivePushParcelPolicy.allowedCaller(0, 10001))
        assertFalse(LivePushParcelPolicy.allowedCaller(10002, 10001))
        assertFalse(LivePushParcelPolicy.allowedCaller(10001, -1))
    }
}
