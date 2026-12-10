package com.rvc.app.nativeengine

/**
 * Causal DPDFNet frame scheduler matching the upstream StreamEnhancer contract:
 * wait for one complete model window, then advance by exactly one hop per frame.
 */
internal class DpdfStreamingFramer(
    private val windowSize: Int = DpdfFft960.SIZE,
    private val hopSize: Int = DpdfFft960.HOP,
) {
    val window = FloatArray(windowSize)
    private val pending = FloatArray(windowSize)
    private var pendingCount = 0
    private var padded = false

    init {
        require(windowSize > 0 && hopSize > 0 && windowSize >= hopSize && windowSize % hopSize == 0)
    }

    /** Append one complete hop; true means [window] now contains a causal model frame. */
    fun push(hop: FloatArray): Boolean {
        require(hop.size == hopSize) { "DPDF input hop must contain exactly $hopSize samples" }
        padded = false
        check(pendingCount + hopSize <= windowSize) { "DPDF frame scheduler overflow" }
        hop.copyInto(pending, pendingCount)
        pendingCount += hopSize
        return if (pendingCount >= windowSize) consumeFrame() else false
    }

    /** Zero-pad one partial final window and return it as a frame, if any input is pending. */
    fun padToNextFrame(): Boolean {
        if (padded || pendingCount == 0) return false
        java.util.Arrays.fill(pending, pendingCount, windowSize, 0f)
        pendingCount = windowSize
        padded = true
        return consumeFrame()
    }

    fun reset() {
        java.util.Arrays.fill(window, 0f)
        java.util.Arrays.fill(pending, 0f)
        pendingCount = 0
        padded = false
    }

    private fun consumeFrame(): Boolean {
        pending.copyInto(window, 0, 0, windowSize)
        val remaining = pendingCount - hopSize
        System.arraycopy(pending, hopSize, pending, 0, remaining)
        java.util.Arrays.fill(pending, remaining, pendingCount, 0f)
        pendingCount = remaining
        return true
    }
}
