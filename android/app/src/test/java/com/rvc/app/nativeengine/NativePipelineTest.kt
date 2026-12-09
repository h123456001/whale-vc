package com.rvc.app.nativeengine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

/**
 * 门限 / 在途块排序 / 下变频 / log-mel / 帧复用 的单测。
 *
 * 都是纯 Kotlin + java.nio，不依赖模型与 Android 运行时。
 */
class NativePipelineTest {

    @Test
    fun `speech gate emits active then two tail blocks then quiet`() {
        val gate = NativeSpeechGate(48000 / 200, NativeRvcEngine.GATE_HOLD)
        val quiet = FloatArray(480)
        val loud = FloatArray(480) { (0.0316 * sin(2.0 * PI * 1000.0 * it / 48000.0)).toFloat() }

        assertEquals(NativeSpeechGate.Decision.QUIET, gate.inspect(quiet, 480, -60f))
        assertEquals(NativeSpeechGate.Decision.ACTIVE, gate.inspect(loud, 480, -60f))
        assertEquals(NativeSpeechGate.Decision.TAIL, gate.inspect(quiet, 480, -60f))
        assertEquals(NativeSpeechGate.Decision.TAIL, gate.inspect(quiet, 480, -60f))
        assertEquals(NativeSpeechGate.Decision.QUIET, gate.inspect(quiet, 480, -60f))
        assertTrue(gate.peakDb < -60f)
    }

    @Test
    fun `block order rejects a fourth in flight block and recovers after finish`() {
        val order = NativeBlockOrder()
        assertEquals(0, order.pending)
        val blocks = (0 until 3).map { order.acquire(480) }
        assertEquals(3, order.pending)
        assertEquals(480, blocks[0].samples)

        assertNull(order.tryAcquire(480, cap = 3))
        order.finish()
        assertEquals(2, order.pending)
        assertNotNull(order.acquire(480))
        assertEquals(3, order.pending)
    }

    @Test
    fun `decimator keeps the dc level and a fixed output length`() {
        val decimator = LiveDecimator()
        val x = FloatArray(16320) { 0.5f }
        val y = decimator.process(x, 0)
        assertEquals(5440, y.size)

        var sum = 0.0
        for (v in y) {
            assertTrue("not finite: $v", v.isFinite())
            sum += v
        }
        assertEquals(0.5, sum / y.size, 0.005)

        // advance=0 是独立整窗，同一输入两次结果必须逐位一致
        val again = decimator.process(x, 0)
        assertEquals(y.size, again.size)
        for (i in y.indices) assertEquals(y[i].toDouble(), again[i].toDouble(), 0.0)
    }

    @Test
    fun `log mel of silence sits on the clamp floor without nan`() {
        val mel = NativeMel.logMel(FloatArray(16320))
        assertEquals(128, mel.size)
        assertEquals(103, mel[0].size)

        val floor = Math.log(1e-5)
        for (row in mel) {
            assertEquals(103, row.size)
            for (v in row) {
                assertTrue("NaN/inf: $v", v.isFinite())
                assertEquals(floor, v.toDouble(), 1e-6)
            }
        }
    }

    @Test
    fun `matching interior frames only reuses bit identical shifted windows`() {
        val base = FloatArray(2000) { it.toFloat() }
        val old = base.copyOfRange(0, 1000)
        val shifted = base.copyOfRange(300, 1300)

        assertTrue(matchingInteriorFrames(old, old, 0, 3, 48, 48).isEmpty())
        assertTrue(matchingInteriorFrames(old, old, 7, 3, 48, 48).isEmpty())
        assertTrue(matchingInteriorFrames(old, FloatArray(1000), 300, 3, 48, 48).isEmpty())

        val shared = matchingInteriorFrames(old, shifted, 300, 3, 48, 48)
        assertFalse(shared.isEmpty())
        assertEquals(16, shared.first)
        assertEquals(217, shared.last)
    }
}
