package com.rvc.app.nativeengine

import org.junit.Assert.*
import org.junit.Test

class DpdfStreamingFramerTest {
    @Test fun firstInferenceWaitsForOneCompleteModelWindow() {
        val framer = DpdfStreamingFramer()
        val firstHop = FloatArray(DpdfFft960.HOP) { (it + 1).toFloat() }
        val secondHop = FloatArray(DpdfFft960.HOP) { (it + 481).toFloat() }

        assertFalse(framer.push(firstHop))
        assertArrayEquals(FloatArray(DpdfFft960.SIZE), framer.window, 0f)
        assertTrue(framer.push(secondHop))
        assertArrayEquals(firstHop + secondHop, framer.window, 0f)
    }

    @Test fun eachFollowingInferenceAdvancesExactlyOneHop() {
        val framer = DpdfStreamingFramer()
        val hops = (0..2).map { hop -> FloatArray(DpdfFft960.HOP) { (hop * DpdfFft960.HOP + it).toFloat() } }

        assertFalse(framer.push(hops[0]))
        assertTrue(framer.push(hops[1]))
        assertTrue(framer.push(hops[2]))
        assertArrayEquals(hops[1] + hops[2], framer.window, 0f)
    }

    @Test fun resetRequiresFreshFullWindowAndClearsOldSamples() {
        val framer = DpdfStreamingFramer()
        val old = FloatArray(DpdfFft960.HOP) { 7f }
        assertFalse(framer.push(old))
        assertTrue(framer.push(old))

        framer.reset()
        assertFalse(framer.push(FloatArray(DpdfFft960.HOP) { 9f }))
        assertTrue(framer.window.all { it == 0f })
    }

    @Test fun finalPartialWindowIsZeroPaddedOnce() {
        val framer = DpdfStreamingFramer()
        val firstHop = FloatArray(DpdfFft960.HOP) { (it + 2).toFloat() }

        assertFalse(framer.push(firstHop))
        assertTrue(framer.padToNextFrame())
        assertArrayEquals(firstHop + FloatArray(DpdfFft960.HOP), framer.window, 0f)
        assertFalse(framer.padToNextFrame())
    }

    @Test fun wrongHopSizeIsRejectedWithoutAdvancingWindow() {
        val framer = DpdfStreamingFramer()
        assertThrows(IllegalArgumentException::class.java) { framer.push(FloatArray(DpdfFft960.HOP - 1)) }
        assertTrue(framer.window.all { it == 0f })
    }
}
