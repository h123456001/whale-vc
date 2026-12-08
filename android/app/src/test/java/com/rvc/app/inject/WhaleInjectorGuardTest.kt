package com.rvc.app.inject

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class WhaleInjectorGuardTest {
    private class FakeLock : AutoCloseable { var closes=0; override fun close(){ closes++ } }

    @Test fun lockAndNoPeersReturnTrue() {
        val l=FakeLock()
        val got=WhaleInjectorGuard.acquireWith("test.pkg", { l }, { emptyList() }, {0L}, {}, {})
        assertTrue(got); assertEquals(0,l.closes)
    }
    @Test fun lockConflictReturnsFalseAndClosesNothing() {
        val got=WhaleInjectorGuard.acquireWith("test.pkg", { throw IOException("occupied") }, { emptyList() }, {0L}, {}, {})
        assertFalse(got)
    }
    @Test fun livePeerAtTimeoutReturnsFalseAndReleasesLock() {
        val l=FakeLock(); var now=0L
        val got=WhaleInjectorGuard.acquireWith("test.pkg", { l }, { listOf(42) }, { now }, { now += it }, {}, timeoutMs=10)
        assertFalse(got); assertEquals(1,l.closes)
    }
    @Test fun invisibleProcScanFailureReturnsFalseAndReleasesLock() {
        val l=FakeLock()
        val got=WhaleInjectorGuard.acquireWith("test.pkg", { l }, { throw SecurityException("hidepid") }, {0L}, {}, {})
        assertFalse(got); assertEquals(1,l.closes)
    }
}
