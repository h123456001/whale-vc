/* Copyright (C) 2026 WhaleVC contributors; SPDX-License-Identifier: GPL-3.0-only */
package com.rvc.app.nativeengine

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.*
import org.junit.Test

class DpdfFftLatencyNativeFeatureTest {
    @Test fun fftDimensionsMatchDpdfHighResolutionProfile() {
        assertEquals(960, DpdfFft960.SIZE)
        assertEquals(480, DpdfFft960.HOP)
        assertEquals(481, DpdfFft960.FREQUENCY_BINS)
    }

    @Test fun mixedRadixForwardAndInverseRoundTripWithinOneTenThousandth() {
        val real = FloatArray(DpdfFft960.SIZE) { i ->
            (0.23 * sin(2.0 * PI * 17 * i / DpdfFft960.SIZE) + 0.31 * cos(2.0 * PI * 83 * i / DpdfFft960.SIZE) + (i % 19) * 0.001).toFloat()
        }
        val imag = FloatArray(DpdfFft960.SIZE) { i -> (0.17 * cos(2.0 * PI * 29 * i / DpdfFft960.SIZE)).toFloat() }
        val originalReal = real.copyOf()
        val originalImag = imag.copyOf()
        DpdfFft960.transform(real, imag)
        DpdfFft960.transform(real, imag, inverse = true)
        val error = maxOf(real.indices.maxOf { kotlin.math.abs(real[it] - originalReal[it]) }, imag.indices.maxOf { kotlin.math.abs(imag[it] - originalImag[it]) })
        assertTrue("round-trip max error=$error", error < 1e-4f)
    }

    @Test fun impulseTransformsToUnitSpectrumAndRoundTrips() {
        val real = FloatArray(DpdfFft960.SIZE).also { it[0] = 1f }
        val imag = FloatArray(DpdfFft960.SIZE)
        DpdfFft960.transform(real, imag)
        assertTrue(real.all { kotlin.math.abs(it - 1f) < 1e-5f })
        assertTrue(imag.all { kotlin.math.abs(it) < 1e-5f })
        DpdfFft960.transform(real, imag, inverse = true)
        assertEquals(1f, real[0], 1e-5f)
        assertTrue(real.drop(1).all { kotlin.math.abs(it) < 1e-5f })
    }

    @Test fun constantSignalProducesOnlyExpectedDcBin() {
        val real = FloatArray(DpdfFft960.SIZE) { 1f }
        val imag = FloatArray(DpdfFft960.SIZE)
        DpdfFft960.transform(real, imag)
        assertEquals(960f, real[0], 1e-3f)
        assertTrue(real.drop(1).all { kotlin.math.abs(it) < 1e-3f })
    }

    @Test fun binCenteredCosineHasExpectedPeakBins() {
        val bin = 37
        val real = FloatArray(DpdfFft960.SIZE) { i -> cos(2.0 * PI * bin * i / DpdfFft960.SIZE).toFloat() }
        val imag = FloatArray(DpdfFft960.SIZE)
        DpdfFft960.transform(real, imag)
        assertEquals(480f, real[bin], 0.02f)
        assertEquals(480f, real[DpdfFft960.SIZE - bin], 0.02f)
    }

    @Test fun vorbisWindowHasExpectedLengthAndIsSymmetric() {
        assertEquals(DpdfFft960.SIZE, DpdfFft960.vorbisWindow.size)
        for (i in 0 until DpdfFft960.SIZE) assertEquals(DpdfFft960.vorbisWindow[i], DpdfFft960.vorbisWindow[DpdfFft960.SIZE - 1 - i], 1e-6f)
    }

    @Test fun vorbisWindowHasPowerComplementaryHalfHopCola() {
        for (i in 0 until DpdfFft960.HOP) assertEquals(1f, DpdfFft960.colaWeight(i), 2e-6f)
    }

    @Test fun applyingVorbisWindowMultipliesEveryFrameSample() {
        val frame = FloatArray(DpdfFft960.SIZE) { 1f }
        DpdfFft960.applyWindow(frame)
        assertArrayEquals(DpdfFft960.vorbisWindow, frame, 0f)
    }

    @Test fun fftRejectsArraysWithWrongLength() {
        val failure = runCatching { DpdfFft960.transform(FloatArray(12), FloatArray(12)) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
    }

    @Test fun windowApplicationRejectsWrongFrameLength() {
        assertTrue(runCatching { DpdfFft960.applyWindow(FloatArray(959)) }.exceptionOrNull() is IllegalArgumentException)
    }

    @Test fun colaWeightRejectsSamplesOutsideHop() {
        assertTrue(runCatching { DpdfFft960.colaWeight(DpdfFft960.HOP) }.exceptionOrNull() is IllegalArgumentException)
    }

    @Test fun outputPrefillMatchesOneTwentyMillisecondModelWindow() {
        assertEquals(48_000, DpdfDenoiser.SAMPLE_RATE)
        assertEquals(2, DpdfDenoiser.LATENCY_HOPS)
        assertEquals(DpdfFft960.SIZE, DpdfDenoiser.LATENCY_SAMPLES)
        assertEquals(20.0, DpdfDenoiser.LATENCY_SAMPLES * 1000.0 / DpdfDenoiser.SAMPLE_RATE, 0.0)
    }

    @Test fun delayLinePrefillsOneModelWindowOfSilence() {
        val line = DpdfDelayLine(DpdfDenoiser.LATENCY_SAMPLES, 4096)
        val input = FloatArray(2_000) { (it + 1).toFloat() }
        val output = FloatArray(input.size)
        line.process(input, output)
        assertTrue(output.take(DpdfDenoiser.LATENCY_SAMPLES).all { it == 0f })
        assertEquals(input[0], output[DpdfDenoiser.LATENCY_SAMPLES], 0f)
        assertEquals(input[input.size - 1 - DpdfDenoiser.LATENCY_SAMPLES], output.last(), 0f)
    }

    @Test fun delayLineLatencyIsIndependentOfInputChunkBoundaries() {
        val line = DpdfDelayLine(8, 32)
        val first = FloatArray(5) { (it + 1).toFloat() }
        val second = FloatArray(9) { (it + 6).toFloat() }
        val out1 = FloatArray(first.size)
        val out2 = FloatArray(second.size)
        line.process(first, out1)
        line.process(second, out2)
        assertArrayEquals(floatArrayOf(0f, 0f, 0f, 0f, 0f), out1, 0f)
        assertArrayEquals(floatArrayOf(0f, 0f, 0f, 1f, 2f, 3f, 4f, 5f, 6f), out2, 0f)
    }

    @Test fun delayLineRemainsOrderedAcrossRingWraparound() {
        val line = DpdfDelayLine(3, 7)
        val input = FloatArray(50) { (it + 1).toFloat() }
        val output = FloatArray(input.size)
        line.process(input, output)
        assertArrayEquals(FloatArray(3) + input.copyOfRange(0, input.size - 3), output, 0f)
    }

    @Test fun delayLineResetRestoresZeroPreroll() {
        val line = DpdfDelayLine(2, 8)
        val first = FloatArray(4) { 1f }
        line.process(first, FloatArray(4))
        line.reset()
        val after = FloatArray(2)
        line.process(floatArrayOf(9f, 10f), after)
        assertArrayEquals(floatArrayOf(0f, 0f), after, 0f)
    }

    @Test fun denoiserTailDrainRetainsOneSampleStreamAcrossSegmentedFlushes() {
        val delay = DpdfDelayLine(delaySamples = 960, capacity = 4096)
        delay.dequeue() // the single output sample returned by process48k(FloatArray(1)).
        val drainer = DpdfTailDrain(delay)
        var prepared = 0
        var reset = 0
        val prepareTail = {
            prepared++
            repeat(480) { delay.enqueue((it + 1).toFloat()) }
        }
        val first = FloatArray(960)
        assertEquals(960, drainer.drain(first, prepareTail) { reset++ })
        assertEquals(479, delay.queuedSamples())
        assertEquals(1, prepared)
        assertEquals(0, reset)
        assertEquals(1f, first.last(), 0f)

        val second = FloatArray(960)
        assertEquals(479, drainer.drain(second, prepareTail) { reset++ })
        assertEquals(0, delay.queuedSamples())
        assertEquals(1, prepared)
        assertEquals(1, reset)
        assertArrayEquals(FloatArray(479) { (it + 2).toFloat() }, second.copyOfRange(0, 479), 0f)
    }

    @Test fun delayLineFlushEmitsQueuedTailInOrder() {
        val line = DpdfDelayLine(3, 16)
        val emitted = FloatArray(2)
        line.process(floatArrayOf(4f, 5f), emitted)
        val tail = FloatArray(5)
        line.flush(tail)
        assertArrayEquals(floatArrayOf(0f, 0f), emitted, 0f)
        assertArrayEquals(floatArrayOf(0f, 4f, 5f, 0f, 0f), tail, 0f)
    }

    @Test fun denoiserProcessPolicyRejectsClosedOrFailedInstances() {
        assertFalse(DpdfDenoiser.isProcessAllowed(closed = true, failed = false))
        assertFalse(DpdfDenoiser.isProcessAllowed(closed = false, failed = true))
    }

    @Test fun denoiserProcessPolicyAllowsHealthyInstance() {
        assertTrue(DpdfDenoiser.isProcessAllowed(closed = false, failed = false))
    }
}
