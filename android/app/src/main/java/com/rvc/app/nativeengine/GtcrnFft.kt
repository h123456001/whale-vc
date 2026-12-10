package com.rvc.app.nativeengine

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Allocation-free radix-2 FFT primitives shared by GTCRN and role-reference analysis. */
object GtcrnFft {
    const val SIZE = 512
    const val HOP = 256
    private val cosTable = FloatArray(SIZE / 2) { cos(2.0 * PI * it / SIZE).toFloat() }
    private val sinTable = FloatArray(SIZE / 2) { sin(2.0 * PI * it / SIZE).toFloat() }
    val sqrtHann = FloatArray(SIZE) { sqrt((0.5 - 0.5 * cos(2.0 * PI * it / SIZE)).coerceAtLeast(0.0)).toFloat() }

    /** In-place complex forward FFT; inverse=true applies 1/N normalization. */
    fun transform(real: FloatArray, imag: FloatArray, inverse: Boolean = false) {
        require(real.size == SIZE && imag.size == SIZE)
        var j = 0
        for (i in 1 until SIZE) {
            var bit = SIZE shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) {
                val r = real[i]; real[i] = real[j]; real[j] = r
                val im = imag[i]; imag[i] = imag[j]; imag[j] = im
            }
        }
        var len = 2
        while (len <= SIZE) {
            val half = len shr 1
            val step = SIZE / len
            var base = 0
            while (base < SIZE) {
                for (k in 0 until half) {
                    val ti = k * step
                    val wr = cosTable[ti]
                    val wi = if (inverse) sinTable[ti] else -sinTable[ti]
                    val odd = base + k + half
                    val even = base + k
                    val tr = wr * real[odd] - wi * imag[odd]
                    val tIm = wr * imag[odd] + wi * real[odd]
                    real[odd] = real[even] - tr; imag[odd] = imag[even] - tIm
                    real[even] += tr; imag[even] += tIm
                }
                base += len
            }
            len = len shl 1
        }
        if (inverse) for (i in 0 until SIZE) { real[i] /= SIZE; imag[i] /= SIZE }
    }

    /** sqrt-Hann analysis followed by sqrt-Hann synthesis has exact 50%-overlap COLA. */
    fun applyAnalysisWindow(frame: FloatArray) {
        require(frame.size == SIZE)
        for (i in frame.indices) frame[i] *= sqrtHann[i]
    }
    fun applySynthesisWindow(frame: FloatArray) = applyAnalysisWindow(frame)

    fun colaWeight(sampleInHop: Int): Float {
        require(sampleInHop in 0 until HOP)
        val i = sampleInHop
        return sqrtHann[i] * sqrtHann[i] + sqrtHann[i + HOP] * sqrtHann[i + HOP]
    }
}
