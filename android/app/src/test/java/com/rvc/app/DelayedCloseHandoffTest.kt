package com.rvc.app

import org.junit.Assert.*
import org.junit.Test

class DelayedCloseHandoffTest {
    @Test fun timeoutHandsOwnershipToWorkerAndClosesExactlyOnce() {
        var closes = 0
        val handoff = DelayedCloseHandoff { closes++ }
        handoff.workerFinished() // worker can finish before join timeout is handled
        handoffAfterJoinTimedOut(workerAlive = true, handoff = handoff)
        handoff.workerFinished()
        handoff.closeByParent()
        assertEquals(1, closes)
        assertTrue(handoff.isClosed())
    }

    @Test fun completedWorkerIsClosedByParentAfterSuccessfulJoin() {
        var closes = 0
        val handoff = DelayedCloseHandoff { closes++ }
        handoff.workerFinished()
        handoffAfterJoinTimedOut(workerAlive = false, handoff)
        assertEquals(1, closes)
    }

    @Test fun delayedWorkerCleanupWaitsForTimeoutHandoff() {
        var closes = 0
        val handoff = DelayedCloseHandoff { closes++ }
        handoffAfterJoinTimedOut(workerAlive = true, handoff = handoff)
        assertEquals(0, closes)
        handoff.workerFinished()
        handoff.workerFinished()
        assertEquals(1, closes)
    }

    @Test fun zeroReadsParkFiveMillisAndFailAtTwenty() {
        val parks = mutableListOf<Long>()
        val failures = mutableListOf<String>()
        val policy = CaptureReadPolicy({ parks.add(it) }, { failures.add(it) })
        repeat(19) { assertFalse(policy.onRead(0)) }
        assertEquals(19, parks.size)
        assertTrue(parks.all { it == 5_000_000L })
        try {
            policy.onRead(0)
            fail("20th consecutive zero must fail")
        } catch (_: IllegalStateException) { }
        assertEquals(1, failures.size)
        assertTrue(failures.single().contains("20 reads"))
        assertEquals(19, parks.size)
    }

    @Test fun positiveReadResetsZeroCounterAndNegativeReadFailsImmediately() {
        val parks = mutableListOf<Long>()
        val failures = mutableListOf<String>()
        val policy = CaptureReadPolicy({ parks.add(it) }, { failures.add(it) })
        repeat(19) { policy.onRead(0) }
        assertTrue(policy.onRead(320))
        repeat(19) { assertFalse(policy.onRead(0)) }
        assertEquals(0, failures.size)
        try {
            policy.onRead(-3)
            fail("negative read must fail")
        } catch (_: IllegalStateException) { }
        assertEquals(1, failures.size)
        assertTrue(failures.single().contains("-3"))
    }
}
