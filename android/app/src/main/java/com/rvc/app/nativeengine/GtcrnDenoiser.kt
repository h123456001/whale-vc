package com.rvc.app.nativeengine

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Stateful streaming adapter for the optional GTCRN 16 kHz complex-STFT model. */
class GtcrnDenoiser(model: File) : AutoCloseable {
    @Volatile private var closed = false
    private val env = OrtEnvironment.getEnvironment()
    private val session = OrtSession.SessionOptions().use { so ->
        so.setIntraOpNumThreads(1)
        env.createSession(model.absolutePath, so)
    }
    private val frame = FloatArray(GtcrnFft.SIZE)
    private val real = FloatArray(GtcrnFft.SIZE)
    private val imag = FloatArray(GtcrnFft.SIZE)
    private val ola = FloatArray(GtcrnFft.SIZE)
    private val spectrum = FloatArray(257 * 2)
    private val convCache = FloatArray(2 * 1 * 16 * 16 * 33)
    private val traCache = FloatArray(2 * 3 * 1 * 1 * 16)
    private val interCache = FloatArray(2 * 1 * 33 * 16)
    private val lowReady = FloatArray(4096)
    private var lowRead = 0
    private var lowWrite = 0
    private var frameFill = 0
    private val firHistory = FloatArray(FIR.size)
    private var firPos = 0
    private var decimatePhase = 0
    private val groupRaw = FloatArray(3)
    private val groupLow = FloatArray(3)
    private val interpolated = FloatArray(3)
    private val highpassRing = Array(HISTORY) { FloatArray(3) }
    private val rawRing = Array(HISTORY) { FloatArray(3) }
    private var inputLowSeq = 0L
    private var outputLowSeq = 0L
    private var previousLow = 0f
    private val stagedOutput = FloatArray(MAX_SAMPLES)
    private var failed = false

    /**
     * Process one capture block in place via a separate output buffer. Returns false on any failure;
     * caller must retain its untouched input and disable GTCRN for the session.
     * 48k→16k uses a 15-tap anti-alias FIR. Frequencies above the model's ~8kHz band are bypassed.
     */
    @Synchronized fun process48k(input: FloatArray, output: FloatArray, count: Int = input.size): Boolean {
        require(count in 0..input.size && count <= output.size && count <= MAX_SAMPLES)
        input.copyInto(output, 0, 0, count)
        if (!processAllowed(closed) || failed) return false
        return try {
            var i = 0
            while (i + 2 < count) {
                var low = 0f
                for (k in 0..2) {
                    val x = input[i + k]
                    firHistory[firPos] = x
                    var filtered = 0f
                    for (t in FIR.indices) filtered += FIR[t] * firHistory[(firPos - t + FIR.size) % FIR.size]
                    firPos = (firPos + 1) % FIR.size
                    groupRaw[k] = x
                    groupLow[k] = filtered
                    if (k == 2) low = filtered
                }
                val seq = inputLowSeq++
                val slot = (seq % HISTORY).toInt()
                for (k in 0..2) {
                    highpassRing[slot][k] = groupRaw[k] - groupLow[k]
                    rawRing[slot][k] = groupRaw[k]
                }
                feedLow(low)
                val available = lowRead != lowWrite
                val enhanced = if (available) lowReady[lowRead++ % lowReady.size] else 0f
                if (available) {
                    interpolate3(previousLow, enhanced, interpolated, 0)
                    previousLow = enhanced
                    val outSlot = (outputLowSeq % HISTORY).toInt()
                    for (k in 0..2) stagedOutput[i + k] = interpolated[k] + highpassRing[outSlot][k]
                    outputLowSeq++
                } else if (seq >= GtcrnFft.SIZE) {
                    val delayed = ((seq - GtcrnFft.SIZE) % HISTORY).toInt()
                    for (k in 0..2) stagedOutput[i + k] = rawRing[delayed][k]
                } else {
                    stagedOutput[i] = 0f; stagedOutput[i + 1] = 0f; stagedOutput[i + 2] = 0f
                }
                i += 3
            }
            while (i < count) { stagedOutput[i] = input[i]; i++ }
            stagedOutput.copyInto(output, 0, 0, count)
            true
        } catch (_: Throwable) {
            failed = true
            resetState()
            input.copyInto(output, 0, 0, count)
            false
        }
    }

    private fun feedLow(sample: Float) {
        frame[frameFill++] = sample
        if (frameFill < GtcrnFft.SIZE) return
        inferFrame()
        System.arraycopy(frame, GtcrnFft.HOP, frame, 0, GtcrnFft.SIZE - GtcrnFft.HOP)
        frameFill = GtcrnFft.SIZE - GtcrnFft.HOP
    }

    private fun inferFrame() {
        for (i in 0 until GtcrnFft.SIZE) { real[i] = frame[i] * GtcrnFft.sqrtHann[i]; imag[i] = 0f }
        GtcrnFft.transform(real, imag)
        for (i in 0 until 257) { spectrum[i * 2] = real[i]; spectrum[i * 2 + 1] = imag[i] }
        val mix = OnnxTensor.createTensor(env, FloatBuffer.wrap(spectrum), longArrayOf(1, 257, 1, 2))
        val conv = OnnxTensor.createTensor(env, FloatBuffer.wrap(convCache), longArrayOf(2, 1, 16, 16, 33))
        val tra = OnnxTensor.createTensor(env, FloatBuffer.wrap(traCache), longArrayOf(2, 3, 1, 1, 16))
        val inter = OnnxTensor.createTensor(env, FloatBuffer.wrap(interCache), longArrayOf(2, 1, 33, 16))
        mix.use { m -> conv.use { c -> tra.use { t -> inter.use { x ->
            session.run(mapOf("mix" to m, "conv_cache" to c, "tra_cache" to t, "inter_cache" to x)).use { result ->
                copyOutput(result, "enh", spectrum)
                copyOutput(result, "conv_cache_out", convCache)
                copyOutput(result, "tra_cache_out", traCache)
                copyOutput(result, "inter_cache_out", interCache)
            }
        } } } }
            for (i in 0 until 257) { real[i] = spectrum[i * 2]; imag[i] = spectrum[i * 2 + 1] }
            for (i in 257 until GtcrnFft.SIZE) {
                val mirror = GtcrnFft.SIZE - i
                real[i] = real[mirror]; imag[i] = -imag[mirror]
            }
            GtcrnFft.transform(real, imag, inverse = true)
            for (i in 0 until GtcrnFft.SIZE) ola[i] += real[i] * GtcrnFft.sqrtHann[i]
            for (i in 0 until GtcrnFft.HOP) lowReady[lowWrite++ % lowReady.size] = ola[i]
            System.arraycopy(ola, GtcrnFft.HOP, ola, 0, GtcrnFft.SIZE - GtcrnFft.HOP)
            java.util.Arrays.fill(ola, GtcrnFft.SIZE - GtcrnFft.HOP, GtcrnFft.SIZE, 0f)
        }

    private fun copyOutput(result: OrtSession.Result, name: String, destination: FloatArray) {
        val value = result.get(name).orElseThrow { IllegalStateException("GTCRN 输出缺失：$name") } as OnnxTensor
        val buffer = value.floatBuffer
        require(buffer.remaining() == destination.size) { "GTCRN 输出 $name 形状/长度不符" }
        buffer.get(destination)
    }

    @Synchronized fun reset() { if (!closed) resetState() }
    private fun resetState() {
        java.util.Arrays.fill(frame, 0f); java.util.Arrays.fill(ola, 0f)
        java.util.Arrays.fill(convCache, 0f); java.util.Arrays.fill(traCache, 0f); java.util.Arrays.fill(interCache, 0f)
        java.util.Arrays.fill(firHistory, 0f)
        for (i in 0 until HISTORY) { java.util.Arrays.fill(highpassRing[i], 0f); java.util.Arrays.fill(rawRing[i], 0f) }
        lowRead=0; lowWrite=0; frameFill=0; firPos=0; decimatePhase=0; inputLowSeq=0; outputLowSeq=0; previousLow=0f
    }
    @Synchronized override fun close() {
        if (closed) return
        closed = true
        runCatching { session.close() }
    }

    companion object {
        internal fun interpolate3(prevEnhanced: Float, enhanced: Float, output: FloatArray, offset: Int = 0) {
            require(offset >= 0 && offset + 3 <= output.size)
            for (k in 0..2) output[offset + k] = prevEnhanced + (enhanced - prevEnhanced) * ((k + 1) / 3f)
        }
        internal fun processAllowed(closed: Boolean): Boolean = !closed

        private const val MAX_SAMPLES = 8192
        private const val HISTORY = 2048
        private val FIR = FloatArray(15) { i ->
            val n = i - 7
            val fc = 0.1458333333 // 7 kHz / 48 kHz
            val sinc = if (n == 0) 2 * fc else sin(2 * Math.PI * fc * n) / (Math.PI * n)
            val window = 0.5 - 0.5 * cos(2 * Math.PI * i / 14.0)
            (sinc * window).toFloat()
        }.also { coeff -> val sum=coeff.sum(); for(i in coeff.indices) coeff[i]/=sum }
    }
}
