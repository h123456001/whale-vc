package com.rvc.app

/** Honest dual latency metrics: measured inference timing is distinct from estimated pipeline delay. */
object LatencyHudPolicy {
    enum class Health { IDLE, FLOWING, ELEVATED, OVERLOAD }
    data class Snapshot(val measuredMs: Long?, val p50Ms: Long?, val pipelineEstimateMs: Long?, val health: Health)

    fun classify(running: Boolean, inferenceBlockMs: Long, lagP50Ms: Long): Health {
        if (!running) return Health.IDLE
        val measured = if (inferenceBlockMs > 0L) inferenceBlockMs else lagP50Ms
        return when {
            measured <= 60L -> Health.FLOWING
            measured <= 120L -> Health.ELEVATED
            else -> Health.OVERLOAD
        }
    }

    fun estimatePipelineMs(hopMs: Long, ringBufferMs: Long, blockMs: Long): Long {
        val a=hopMs.coerceAtLeast(0L); val b=ringBufferMs.coerceAtLeast(0L); val c=blockMs.coerceAtLeast(0L)
        return try { Math.addExact(Math.addExact(a,b),c) } catch (_: ArithmeticException) { Long.MAX_VALUE }
    }

    fun snapshot(running: Boolean, inferenceBlockMs: Long, lagP50Ms: Long, hopMs: Long, ringBufferMs: Long): Snapshot {
        if (!running) return Snapshot(null, null, null, Health.IDLE)
        val measured = inferenceBlockMs.takeIf { it > 0L } ?: lagP50Ms.takeIf { it > 0L }
        return Snapshot(measured, lagP50Ms.takeIf { it > 0L }, estimatePipelineMs(hopMs, ringBufferMs, measured ?: 0L), classify(true,inferenceBlockMs,lagP50Ms))
    }
}
