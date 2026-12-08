package com.rvc.app.inject

import org.junit.Assert.*
import org.junit.Test

class ExclusiveProcessGateTest {
    private class Lock(var closed: Int = 0) : AutoCloseable { override fun close() { closed++ } }

    @Test fun lockAndEmptyScanAcquireAndRetainLock() {
        val lock = Lock(); var now = 0L
        val gate = ExclusiveProcessGate({ lock }, { emptyList() }, { now }, { now += it })
        assertTrue(gate.acquire()); assertEquals(0, lock.closed)
        assertTrue(gate.acquire())
    }
    @Test fun secondAcquireWhileRetainingLockFailsClosedIfPeerAppears() {
        val lock=Lock(); var scans=0
        val gate=ExclusiveProcessGate({ lock }, { if (scans++ == 0) emptyList() else listOf(99) }, {0L}, {}, timeoutMs=0)
        assertTrue(gate.acquire())
        assertFalse(gate.acquire())
        assertEquals(0,lock.closed)
    }
    @Test fun lockOpenerFailureFailsClosed() {
        val gate = ExclusiveProcessGate({ error("occupied") }, { emptyList() }, timeoutMs = 0)
        assertFalse(gate.acquire())
    }
    @Test fun peerRemainingPastDeadlineFailsClosedAndClosesLock() {
        val lock=Lock(); var now=0L
        val gate=ExclusiveProcessGate({ lock }, { listOf(42) }, { now }, { now += it }, timeoutMs=20)
        assertFalse(gate.acquire()); assertEquals(1, lock.closed)
    }
    @Test fun peerScanFailureFailsClosedAndClosesLock() {
        val lock=Lock(); val gate=ExclusiveProcessGate({ lock }, { error("proc unreadable") }, timeoutMs=0)
        assertFalse(gate.acquire()); assertEquals(1, lock.closed)
    }
    @Test fun transientPeerDisappearsBeforeDeadline() {
        val lock=Lock(); var now=0L; var scans=0
        val gate=ExclusiveProcessGate({ lock }, { if (scans++ == 0) listOf(7) else emptyList() }, { now }, { now += it }, timeoutMs=20)
        assertTrue(gate.acquire()); assertEquals(0, lock.closed)
    }
}
