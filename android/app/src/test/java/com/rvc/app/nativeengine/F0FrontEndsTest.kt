package com.rvc.app.nativeengine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * F0 前端单测（Rmvpe / Fcpe / padMel）。
 *
 * 期望值不是抄常量，而是按源码公式独立算出来的：
 *  - RMVPE：cents[cls] = 20*cls + 1997.3794084376191，hz = 10*2^(cents/1200)
 *  - FCPE ：cents 为 linspace(1200*log2(32.70/10), 1200*log2(1975.5/10), 360)
 *  - f0→pitch：m = 1127*ln(1+f/700)，再线性映射到 1..255 并 rint
 */
class F0FrontEndsTest {
    private val centsBase = 1997.3794084376191

    private fun rmvpeHz(cls: Int): Double =
        10.0 * Math.pow(2.0, (20.0 * cls + centsBase) / 1200.0)

    private fun fcpeHz(cls: Int): Double {
        val a = 1200.0 * Math.log(32.70 / 10) / Math.log(2.0)
        val b = 1200.0 * Math.log(1975.5 / 10) / Math.log(2.0)
        return 10.0 * Math.pow(2.0, (a + (b - a) * cls / 359) / 1200.0)
    }

    @Test
    fun `rmvpe decode maps a single peak to the cents formula`() {
        val cls = 200
        val row = FloatArray(360)
        row[cls] = 1f
        val f0 = Rmvpe.decode(arrayOf(row))
        assertEquals(1, f0.size)
        assertEquals(rmvpeHz(cls), f0[0].toDouble(), 1e-3)
    }

    @Test
    fun `rmvpe decode treats a peak at or below the threshold as unvoiced`() {
        val atThreshold = FloatArray(360).also { it[100] = 0.03f }
        assertEquals(0.0, Rmvpe.decode(arrayOf(atThreshold))[0].toDouble(), 0.0)

        val above = FloatArray(360).also { it[100] = 0.031f }
        assertTrue(Rmvpe.decode(arrayOf(above))[0] > 0f)
    }

    @Test
    fun `rmvpe flat decode honours the row stride`() {
        val stride = 364
        val flat = FloatArray(stride * 2)
        flat[50] = 1f
        flat[stride + 150] = 1f
        val f0 = Rmvpe.decode(flat, frames = 2, stride = stride)
        assertEquals(2, f0.size)
        assertEquals(rmvpeHz(50), f0[0].toDouble(), 1e-3)
        assertEquals(rmvpeHz(150), f0[1].toDouble(), 1e-3)
    }

    @Test
    fun `f0 to pitch maps 440 hz to mel level 122`() {
        val (pitch, pitchf) = Rmvpe.f0ToPitch(floatArrayOf(440f), 0f)
        assertEquals(1, pitch.size)
        assertEquals(122L, pitch[0])
        assertEquals(440.0, pitchf[0].toDouble(), 0.0)
    }

    @Test
    fun `f0 to pitch doubles f0 for twelve semitones`() {
        val (base, baseF) = Rmvpe.f0ToPitch(floatArrayOf(440f), 0f)
        val (shifted, shiftedF) = Rmvpe.f0ToPitch(floatArrayOf(440f), 12f)
        assertEquals(880.0, shiftedF[0].toDouble(), 0.01)
        assertEquals(217L, shifted[0])
        assertEquals(95L, shifted[0] - base[0])
        assertEquals(440.0, baseF[0].toDouble(), 0.0)
    }

    @Test
    fun `f0 to pitch clamps silence to one and zero pitchf`() {
        val (pitch, pitchf) = Rmvpe.f0ToPitch(floatArrayOf(0f, 0f))
        assertEquals(1L, pitch[0])
        assertEquals(1L, pitch[1])
        assertEquals(0.0, pitchf[0].toDouble(), 0.0)
        assertEquals(0.0, pitchf[1].toDouble(), 0.0)
    }

    @Test
    fun `fcpe decode applies the threshold and local argmax`() {
        val quiet = FloatArray(360).also { it[180] = 0.005f }
        assertEquals(0.0, Fcpe.decode(quiet, 1)[0].toDouble(), 0.0)

        val loud = FloatArray(360).also { it[180] = 0.007f }
        val f0 = Fcpe.decode(loud, 1)[0]
        assertTrue(f0 > 0f)
        assertEquals(fcpeHz(180), f0.toDouble(), 1e-2)
    }

    @Test
    fun `pad mel mirrors frames up to a multiple of thirty two`() {
        val frames = 100
        val mel = Array(128) { m -> FloatArray(frames) { t -> (m * 1000 + t).toFloat() } }
        val (flat, total) = Rmvpe.padMel(mel)
        assertEquals(128, total)
        assertEquals(128 * 128, flat.size)

        val row = 3
        for (t in 0 until frames) {
            assertEquals(mel[row][t].toDouble(), flat[row * total + t].toDouble(), 0.0)
        }
        // j=100 -> k = 2*(100-1)-100 = 98；j=127 -> k = 198-127 = 71
        assertEquals(mel[row][98].toDouble(), flat[row * total + 100].toDouble(), 0.0)
        assertEquals(mel[row][71].toDouble(), flat[row * total + 127].toDouble(), 0.0)
    }
}
