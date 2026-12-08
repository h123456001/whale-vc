package com.rvc.app

/** Parent owns cleanup until it either closes or hands it to a worker. All transitions are race-safe. */
internal class DelayedCloseHandoff(private val closeResources: () -> Unit) {
    private enum class State { PARENT, WORKER, CLOSED }
    private var state = State.PARENT
    private var workerDone = false

    @Synchronized fun handoffToWorker(): Boolean {
        if (state == State.CLOSED) return false
        if (state == State.PARENT) state = State.WORKER
        if (workerDone) closeOnce()
        return state == State.WORKER || state == State.CLOSED
    }

    @Synchronized fun workerFinished() {
        workerDone = true
        if (state == State.WORKER) closeOnce()
    }

    @Synchronized fun closeByParent() {
        if (state == State.PARENT) closeOnce()
    }

    private fun closeOnce() {
        if (state == State.CLOSED) return
        state = State.CLOSED
        closeResources()
    }

    @Synchronized fun isClosed(): Boolean = state == State.CLOSED
}

/** Deterministic policy: if the worker survived join, it owns eventual cleanup. */
internal fun handoffAfterJoinTimedOut(workerAlive: Boolean, handoff: DelayedCloseHandoff) {
    if (workerAlive) handoff.handoffToWorker() else handoff.closeByParent()
}

/** Capture read policy, isolated for deterministic JVM tests. */
internal class CaptureReadPolicy(
    private val park: (Long) -> Unit,
    private val fail: (String) -> Unit,
    private val maxZeroReads: Int = 20,
) {
    private var zeroReads = 0

    /** Returns false for an ordinary zero read; throws on fatal negative or excessive zeros. */
    fun onRead(result: Int): Boolean {
        if (result < 0) {
            fail("AudioRecord read failed: $result")
            throw IllegalStateException("AudioRecord read failed: $result")
        }
        if (result > 0) { zeroReads = 0; return true }
        zeroReads++
        if (zeroReads >= maxZeroReads) {
            fail("AudioRecord repeatedly returned 0 ($zeroReads reads)")
            throw IllegalStateException("AudioRecord repeatedly returned 0 ($zeroReads reads)")
        }
        park(5_000_000L)
        return false
    }
}
