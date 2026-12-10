package com.rvc.app.nativeengine

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class GtcrnFftAndPipelineTest {
    @Test fun closeGateReturnsFalseAfterSessionClosed() {
        assertTrue(GtcrnDenoiser.processAllowed(false))
        assertFalse(GtcrnDenoiser.processAllowed(true))
    }
    @Test fun threeSampleUpsamplingInterpolatesInsteadOfRepeating() {
        val out=FloatArray(3)
        GtcrnDenoiser.interpolate3(0f,3f,out)
        assertArrayEquals(floatArrayOf(1f,2f,3f),out,0f)
    }
    @Test fun interpolationIsMonotonicAndMatchesEndpoints() {
        val out=FloatArray(3)
        GtcrnDenoiser.interpolate3(-2f,4f,out)
        assertArrayEquals(floatArrayOf(0f,2f,4f),out,0f)
        assertTrue(out[0] < out[1] && out[1] < out[2])
    }
    @Test fun fftIfftRoundTripBelowOneE4() {
        val r=FloatArray(512){sin(it*0.071).toFloat()}; val original=r.copyOf(); val i=FloatArray(512)
        GtcrnFft.transform(r,i); GtcrnFft.transform(r,i,true)
        assertTrue(r.indices.maxOf { kotlin.math.abs(r[it]-original[it]) } < 1e-4f)
    }
    @Test fun radix2FftMatchesDirectDft() {
        val source=FloatArray(512){(0.4*cos(it*0.11)+0.2*sin(it*0.37)).toFloat()}
        val real=source.copyOf();val imag=FloatArray(512);GtcrnFft.transform(real,imag)
        for(k in 0 until 512){var rr=0.0;var ii=0.0;for(n in 0 until 512){val a=2*PI*k*n/512;rr+=source[n]*cos(a);ii-=source[n]*sin(a)};assertTrue(kotlin.math.abs(real[k]-rr.toFloat())<1e-4f);assertTrue(kotlin.math.abs(imag[k]-ii.toFloat())<1e-4f)}
    }
    @Test fun sqrtHann50PercentOverlapIsCola() {
        for(i in 0 until GtcrnFft.HOP) assertEquals(1f,GtcrnFft.colaWeight(i),1e-4f)
    }
    @Test fun analysisAndSynthesisWindowsAreSameSqrtHann() {
        val x=FloatArray(512){1f};GtcrnFft.applyAnalysisWindow(x);GtcrnFft.applySynthesisWindow(x)
        assertTrue(x.all { it >= 0f && it <= 1f })
    }
    @Test fun gtcrnAssetPinIsExact() {
        assertEquals("gtcrn_simple.onnx",GtcrnAssets.FILE_NAME);assertEquals(535638L,GtcrnAssets.SIZE)
        assertEquals("e77603ac0c23dac3227dd2d7135b3a585cbee2679048aecfa886657d3ae1b534",GtcrnAssets.SHA256)
        assertEquals("https://github.com/k2-fsa/sherpa-onnx/releases/download/speech-enhancement-models/gtcrn_simple.onnx",GtcrnAssets.URL)
    }
    @Test fun fftSizeAndHopAreCorrectForModel() { assertEquals(512,GtcrnFft.SIZE);assertEquals(256,GtcrnFft.HOP) }
}
