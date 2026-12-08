package com.rvc.app.inject

/**
 * JVM-testable fail-closed single-owner acquisition policy. Any uncertainty about the peer set
 * or lock acquisition denies ownership. Production provides an exclusive local socket opener.
 */
class ExclusiveProcessGate(
    private val openLock: () -> AutoCloseable,
    private val scanPeers: () -> List<Int>,
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val sleep: (Long) -> Unit = Thread::sleep,
    private val timeoutMs: Long = 4_000L,
) {
    private var retainedLock: AutoCloseable? = null

    @Synchronized fun acquire(log: (String) -> Unit = {}): Boolean {
        if (retainedLock != null) return try { scanPeers().isEmpty() } catch (t: Throwable) { log("singleton peer scan failed: ${t.message}"); false }
        val lock = try { openLock() } catch (t: Throwable) {
            log("singleton lock acquisition failed: ${t.message}")
            return false
        }
        var acquired = false
        try {
            val deadline = nowMs() + timeoutMs
            while (true) {
                val peers = try { scanPeers() } catch (t: Throwable) {
                    log("singleton peer scan failed: ${t.message}")
                    return false
                }
                if (peers.isEmpty()) { acquired = true; retainedLock = lock; return true }
                if (nowMs() >= deadline) {
                    log("singleton peers remain after ${timeoutMs}ms: $peers")
                    return false
                }
                try { sleep(minOf(100L, maxOf(1L, deadline - nowMs()))) } catch (t: Throwable) {
                    log("singleton wait interrupted: ${t.message}")
                    return false
                }
            }
        } finally {
            if (!acquired) runCatching { lock.close() }
        }
    }
}
