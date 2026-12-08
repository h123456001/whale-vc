package com.rvc.app.inject

import org.junit.Assert.*
import org.junit.Test

class BinderIdentityGateTest {
    private data class Token(val id: Int)

    @Test fun staleGenerationCannotClaimSuccessorBinder() {
        val gate = BinderIdentityGate<Token>()
        val old = Token(1); val fresh = Token(2)
        gate.publish(old)
        val oldSnapshot = gate.current()
        gate.publish(fresh)
        assertFalse(gate.claim(oldSnapshot))
        assertSame(fresh, gate.current())
    }

    @Test fun staleGenerationFailureCannotClaimSuccessorAfterRecheckWindow() {
        val gate = BinderIdentityGate<Token>()
        val token1 = Token(1); val token2 = Token(2)
        gate.publish(token1)
        val capturedAfterEnsureBound = gate.current()
        // Model: gen 1 passed pre-arm owner check; gen 2 takes ownership and receives token2.
        gate.publish(token2)
        val gen1Started = gate.claim(capturedAfterEnsureBound)
        assertFalse(gen1Started)
        assertSame(token2, gate.current())
    }

    @Test fun releasedOwnerCanStopOnlyCapturedOldToken() {
        val gate = BinderIdentityGate<Token>()
        val old = Token(1)
        gate.publish(old)
        val captured = gate.current()
        // release(gen=1) sets owner to zero and detaches its token; no new token may be affected.
        assertTrue(gate.claim(captured))
        assertNull(gate.current())
        assertFalse(gate.claim(captured))
    }

    @Test fun onlySameBinderCanBeClaimedAfterReleaseOrReplacement() {
        val gate = BinderIdentityGate<Token>()
        val old = Token(1); val fresh = Token(2)
        gate.publish(old)
        val captured = gate.current()
        gate.publish(fresh)
        assertFalse(gate.claim(captured))
        assertSame(fresh, gate.current())
        gate.publish(null)
        assertFalse(gate.claim(captured))
    }

    @Test fun oldGenerationFailureAfterNewGenerationDoesNotStopNewToken() {
        val gate = BinderIdentityGate<Token>()
        val gen1Token = Token(1); val gen2Token = Token(2)
        gate.publish(gen1Token)
        val captured = gate.current()
        // Old gen passed its pre-arm ownership check; new gen takes ownership/binds before old arm returns.
        gate.publish(gen2Token)
        assertFalse(gate.claim(captured)) // both started=false and late arm-error cleanup use this gate
        assertSame(gen2Token, gate.current())
    }

    @Test fun releaseToZeroAllowsOnlyItsCapturedBinderStop() {
        val gate = BinderIdentityGate<Token>()
        val gen1Token = Token(1)
        gate.publish(gen1Token)
        val captured = gate.current()
        assertTrue(gate.claim(captured)) // release(gen=1) already detached token
        assertFalse(gate.claim(captured)) // delayed gen=1 completion cannot act again
        assertNull(gate.current())
    }

    @Test fun expectedBinderCanBeClaimedExactlyOnce() {
        val gate = BinderIdentityGate<Token>()
        val token = Token(1)
        gate.publish(token)
        val captured = gate.current()
        assertTrue(gate.claim(captured))
        assertFalse(gate.claim(captured))
        assertNull(gate.current())
    }
}
