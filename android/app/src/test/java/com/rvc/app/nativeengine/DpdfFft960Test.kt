package com.rvc.app.nativeengine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class DpdfFft960Test {
    @Test fun fftInverseRoundTrip() {
        val random = Random(0x960)
        val real = FloatArray(DpdfFft960.SIZE) { random.nextFloat() * 2f - 1f }
        val imag = FloatArray(DpdfFft960.SIZE) { random.nextFloat() * 2f - 1f }
        val originalReal = real.copyOf()
        val originalImag = imag.copyOf()

        DpdfFft960.transform(real, imag)
        DpdfFft960.transform(real, imag, inverse = true)

        for (i in real.indices) {
            assertEquals("real[$i]", originalReal[i], real[i], 2e-5f)
            assertEquals("imag[$i]", originalImag[i], imag[i], 2e-5f)
        }
    }

    @Test fun mixedRadixMatchesDirectDftAtRepresentativeBins() {
        val real = FloatArray(DpdfFft960.SIZE) { i -> sin(0.017 * i).toFloat() + (i % 19) * 0.002f }
        val imag = FloatArray(DpdfFft960.SIZE) { i -> cos(0.023 * i).toFloat() * 0.3f }
        val inputReal = real.copyOf()
        val inputImag = imag.copyOf()
        DpdfFft960.transform(real, imag)

        for (k in intArrayOf(0, 1, 14, 15, 63, 64, 127, 479, 480, 959)) {
            var expectedReal = 0.0
            var expectedImag = 0.0
            for (n in 0 until DpdfFft960.SIZE) {
                val angle = 2.0 * PI * k * n / DpdfFft960.SIZE
                expectedReal += inputReal[n] * cos(angle) + inputImag[n] * sin(angle)
                expectedImag += inputImag[n] * cos(angle) - inputReal[n] * sin(angle)
            }
            assertEquals("real bin $k", expectedReal.toFloat(), real[k], 2e-3f)
            assertEquals("imag bin $k", expectedImag.toFloat(), imag[k], 2e-3f)
        }
    }

    @Test fun vorbisWindowHasFiftyPercentPowerCola() {
        for (i in 0 until DpdfFft960.HOP) {
            assertEquals("sample $i", 1f, DpdfFft960.colaWeight(i), 2e-6f)
        }
    }

    @Test fun delayLinePreservesExactConfiguredLatencyAndFlushesZeros() {
        val delay = DpdfDelayLine(delaySamples = 8, capacity = 32)
        val input = FloatArray(20) { (it + 1).toFloat() }
        val output = FloatArray(input.size)
        delay.process(input, output)

        for (i in 0 until 8) assertEquals(0f, output[i], 0f)
        for (i in 8 until input.size) assertEquals(input[i - 8], output[i], 0f)
        val tail = FloatArray(8)
        delay.flush(tail)
        for (i in tail.indices) assertEquals(input[input.size - 8 + i], tail[i], 0f)
        delay.reset()
        assertFalse(output[0] != 0f)
        assertTrue(DpdfDenoiser.isProcessAllowed(closed = false, failed = false))
        assertFalse(DpdfDenoiser.isProcessAllowed(closed = true, failed = false))
    }

    @Test fun modelDownloadPinMatchesRequiredArtifact() {
        assertEquals("dpdfnet2_48khz_hr.onnx", DpdfAssets.FILE_NAME)
        assertEquals(10_596_848L, DpdfAssets.SIZE)
        assertEquals("0b399f8a58dc4d70d8cd97541f5c39869406145193b957d00a03b66070944928", DpdfAssets.SHA256)
        assertTrue(DpdfAssets.URL.startsWith("https://"))
    }
}
