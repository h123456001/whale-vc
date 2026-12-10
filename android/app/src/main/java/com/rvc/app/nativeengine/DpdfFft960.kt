package com.rvc.app.nativeengine

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Mixed-radix 960-point FFT (960 = 15 * 64), with no quadratic 960-point DFT. */
object DpdfFft960 {
    const val SIZE = 960
    const val HOP = 480
    const val FREQUENCY_BINS = SIZE / 2 + 1

    private const val RADIX = 15
    private const val SUB_FFT = 64
    private const val SCRATCH_SIZE = 1 shl 6

    private val cos64 = FloatArray(SUB_FFT / 2) { cos(2.0 * PI * it / SUB_FFT).toFloat() }
    private val sin64 = FloatArray(SUB_FFT / 2) { sin(2.0 * PI * it / SUB_FFT).toFloat() }
    private val cos15 = Array(RADIX) { k -> FloatArray(RADIX) { n -> cos(2.0 * PI * k * n / RADIX).toFloat() } }
    private val sin15 = Array(RADIX) { k -> FloatArray(RADIX) { n -> sin(2.0 * PI * k * n / RADIX).toFloat() } }
    private val cosTwiddle = Array(RADIX) { n -> FloatArray(SUB_FFT) { k -> cos(2.0 * PI * n * k / SIZE).toFloat() } }
    private val sinTwiddle = Array(RADIX) { n -> FloatArray(SUB_FFT) { k -> sin(2.0 * PI * n * k / SIZE).toFloat() } }
    private val workReal = FloatArray(SCRATCH_SIZE)
    private val workImag = FloatArray(SCRATCH_SIZE)
    private val stageReal = FloatArray(SIZE)
    private val stageImag = FloatArray(SIZE)
    private val outputReal = FloatArray(SIZE)
    private val outputImag = FloatArray(SIZE)

    /** Vorbis window used by the DPDFNet 48 kHz high-resolution export. */
    val vorbisWindow: FloatArray = FloatArray(SIZE) { i ->
        val inner = sin(PI * (i + 0.5) / SIZE)
        sin(PI * 0.5 * inner * inner).toFloat()
    }

    /** In-place complex forward transform; inverse=true applies 1/960 normalization. */
    @Synchronized fun transform(real: FloatArray, imag: FloatArray, inverse: Boolean = false) {
        require(real.size == SIZE && imag.size == SIZE) { "DPDF FFT requires 960 real and imaginary samples" }
        val direction = if (inverse) 1.0f else -1.0f

        // 15 interleaved radix-2 FFTs, with n = n1 + 15*n2.
        for (n1 in 0 until RADIX) {
            for (n2 in 0 until SUB_FFT) {
                val source = n1 + RADIX * n2
                workReal[n2] = real[source]
                workImag[n2] = imag[source]
            }
            radix64(workReal, workImag, inverse)
            val row = n1 * SUB_FFT
            for (k2 in 0 until SUB_FFT) {
                val wr = cosTwiddle[n1][k2]
                val wi = direction * sinTwiddle[n1][k2]
                val r = workReal[k2]
                val im = workImag[k2]
                stageReal[row + k2] = r * wr - im * wi
                stageImag[row + k2] = r * wi + im * wr
            }
        }

        // The remaining radix-15 transforms are small; direct 15-point sums are cheap.
        for (k2 in 0 until SUB_FFT) {
            for (k1 in 0 until RADIX) {
                var sumReal = 0f
                var sumImag = 0f
                for (n1 in 0 until RADIX) {
                    val r = stageReal[n1 * SUB_FFT + k2]
                    val im = stageImag[n1 * SUB_FFT + k2]
                    val wr = cos15[k1][n1]
                    val wi = direction * sin15[k1][n1]
                    sumReal += r * wr - im * wi
                    sumImag += r * wi + im * wr
                }
                val destination = k2 + SUB_FFT * k1
                outputReal[destination] = sumReal
                outputImag[destination] = sumImag
            }
        }
        val scale = if (inverse) 1f / RADIX else 1f
        for (i in 0 until SIZE) {
            real[i] = outputReal[i] * scale
            imag[i] = outputImag[i] * scale
        }
    }

    /** sqrt-like complementary Vorbis windows satisfy the 50% overlap power-COLA condition. */
    fun colaWeight(sampleInHop: Int): Float {
        require(sampleInHop in 0 until HOP)
        val first = vorbisWindow[sampleInHop]
        val second = vorbisWindow[sampleInHop + HOP]
        return first * first + second * second
    }

    fun applyWindow(frame: FloatArray) {
        require(frame.size == SIZE)
        for (i in frame.indices) frame[i] *= vorbisWindow[i]
    }

    private fun radix64(real: FloatArray, imag: FloatArray, inverse: Boolean) {
        var j = 0
        for (i in 1 until SUB_FFT) {
            var bit = SUB_FFT shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val r = real[i]; real[i] = real[j]; real[j] = r
                val im = imag[i]; imag[i] = imag[j]; imag[j] = im
            }
        }
        var length = 2
        while (length <= SUB_FFT) {
            val half = length shr 1
            val step = SUB_FFT / length
            var base = 0
            while (base < SUB_FFT) {
                for (k in 0 until half) {
                    val tableIndex = k * step
                    val wr = cos64[tableIndex]
                    val wi = (if (inverse) 1f else -1f) * sin64[tableIndex]
                    val even = base + k
                    val odd = even + half
                    val tr = wr * real[odd] - wi * imag[odd]
                    val ti = wr * imag[odd] + wi * real[odd]
                    real[odd] = real[even] - tr
                    imag[odd] = imag[even] - ti
                    real[even] += tr
                    imag[even] += ti
                }
                base += length
            }
            length = length shl 1
        }
        if (inverse) {
            for (i in 0 until SUB_FFT) {
                real[i] /= SUB_FFT
                imag[i] /= SUB_FFT
            }
        }
    }
}
