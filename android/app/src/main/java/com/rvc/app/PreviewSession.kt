package com.rvc.app

import java.util.concurrent.atomic.AtomicInteger

/** Native preview session ownership and diagnostic exclusion. */
object PreviewSession {
    private val seq = AtomicInteger(0)
    private val lock = Any()

    @Volatile var ownerSession: Int = 0
        private set
    @Volatile var lastStartedSession: Int = 0
        private set
    @Volatile var stopRequested: Int = 0
        private set
    @Volatile var startRejectedByDiag: Int = 0
        private set

    private var diagActive = false
    private var diagToken = 0

    fun beginIfNoDiag(): Int? = synchronized(lock) {
        if (diagActive) {
            startRejectedByDiag++
            return@synchronized null
        }
        beginLocked()
    }

    fun begin(): Int = synchronized(lock) { beginLocked() }

    private fun beginLocked(): Int {
        val id = seq.incrementAndGet()
        lastStartedSession = id
        ownerSession = id
        stopRequested = 0
        return id
    }

    fun isDiagActive(): Boolean = synchronized(lock) { diagActive }
    fun noteStartRejectedByDiag() { synchronized(lock) { startRejectedByDiag++ } }
    fun isOwner(sid: Int): Boolean = sid != 0 && sid == ownerSession
    fun isStopped(sid: Int): Boolean = sid != 0 && sid == stopRequested
    fun requestStop(sid: Int) { if (sid != 0) stopRequested = sid }

    fun abandon(sid: Int): Boolean = synchronized(lock) {
        if (sid == 0 || ownerSession != sid) return@synchronized false
        ownerSession = 0
        true
    }

    /** End the owning native session and run its local cleanup action once. */
    fun endIfOwner(sid: Int, cleanup: () -> Unit): Boolean {
        val owns = synchronized(lock) {
            if (sid == 0 || ownerSession != sid) false else {
                ownerSession = 0
                true
            }
        }
        if (!owns) return false
        runCatching(cleanup)
        return true
    }

    class DiagLease internal constructor(private val token: Int) : AutoCloseable {
        fun stillValid(): Boolean = synchronized(lock) { diagActive && diagToken == token }

        override fun close() {
            synchronized(lock) {
                if (diagToken == token) {
                    diagToken = 0
                    diagActive = false
                }
            }
        }
    }

    fun acquireDiagLease(): DiagLease? = synchronized(lock) {
        if (ownerSession != 0 || diagActive) return@synchronized null
        diagToken++
        if (diagToken == 0) diagToken++
        diagActive = true
        DiagLease(diagToken)
    }

    fun resetForTest() {
        synchronized(lock) {
            ownerSession = 0
            lastStartedSession = 0
            stopRequested = 0
            diagActive = false
            diagToken = 0
            startRejectedByDiag = 0
            seq.set(0)
        }
    }
}
