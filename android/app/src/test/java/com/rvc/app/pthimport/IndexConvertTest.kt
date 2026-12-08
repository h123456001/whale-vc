package com.rvc.app.pthimport

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class IndexConvertTest {
    @Test fun singleVoicePassesThrough() { assertEquals("mira", IndexConvert.pickVoice("any.index", listOf("mira"))) }
    @Test fun longestVoiceMatchWins() { assertEquals("mira_blue", IndexConvert.pickVoice("MIRA_BLUE_v2.index", listOf("mira", "mira_blue"))) }
    @Test fun noMatchAndShortNamesReturnNull() {
        assertNull(IndexConvert.pickVoice("other.index", listOf("mira", "luna")))
        assertNull(IndexConvert.pickVoice("ab.index", listOf("a", "b")))
    }
    @Test fun validIwFlConvertsToAtriidx1() {
        val out = File.createTempFile("atriidx", ".bin")
        try {
            val info = FaissImport.convert(ByteArrayInputStream(iwFl()), out)
            assertEquals(8, info.d); assertEquals(4L, info.ntotal); assertEquals(4, info.kept); assertEquals(1, info.lists)
            assertEquals("ATRIIDX1", String(out.readBytes(), 0, 8, Charsets.US_ASCII)); assertEquals(204L, out.length())
        } finally { out.delete() }
    }
    @Test fun oversizedNlistAndQnAreRejectedBeforeCentroidAllocationForFileAndStream() {
        val bytes = iwFl(d = 768, nlist = 1).copyOf(98).also { b ->
            val le = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
            le.putLong(37, 200_000L)
            le.putInt(57, 768)
            le.putLong(90, 153_600_000L)
        }
        val out = File.createTempFile("atriidx-hostile", ".bin")
        val input = File.createTempFile("atriidx-hostile-in", ".index")
        try {
            input.writeBytes(bytes)
            val fileError = assertThrows(IllegalArgumentException::class.java) {
                FaissImport.convert(input, out, maxBytes = 64L * 1024 * 1024)
            }
            assertTrue(fileError.message!!.contains("聚类中心超过"))
            val streamError = assertThrows(IllegalArgumentException::class.java) {
                FaissImport.convert(ByteArrayInputStream(bytes), out, maxBytes = 16L * 1024 * 1024)
            }
            assertTrue(streamError.message!!.contains("聚类中心超过"))
        } finally { out.delete(); input.delete() }
    }

    @Test fun nlistLongThatWouldWrapToSmallIntIsRejected() {
        val bytes = iwFl().also { ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).putLong(37, 0x1_0000_0001L) }
        val out = File.createTempFile("atriidx-wrap", ".bin")
        try {
            val error = assertThrows(IllegalArgumentException::class.java) { FaissImport.convert(ByteArrayInputStream(bytes), out) }
            assertTrue(error.message!!.contains("nlist"))
        } finally { out.delete() }
    }

    @Test fun centroidMemoryBudgetIsCheckedBeforeAllocationAndValidIndexStillConverts() {
        val out = File.createTempFile("atriidx-budget", ".bin")
        try {
            val error = assertThrows(IllegalArgumentException::class.java) {
                FaissImport.convert(ByteArrayInputStream(iwFl()), out, maxBytes = 64)
            }
            assertTrue(error.message!!.contains("内存预算"))
            val valid = FaissImport.convert(ByteArrayInputStream(iwFl()), out, maxBytes = 1024 * 1024)
            assertEquals(4, valid.kept)
        } finally { out.delete() }
    }

    @Test fun fileLengthPreflightRejectsTruncatedCentroidsBeforeAllocation() {
        val bytes = iwFl().copyOf(98)
        val input = File.createTempFile("atriidx-truncated", ".index")
        val out = File.createTempFile("atriidx-truncated-out", ".bin")
        try {
            input.writeBytes(bytes)
            val error = assertThrows(IllegalArgumentException::class.java) {
                FaissImport.convert(input, out, maxBytes = 1024 * 1024)
            }
            assertTrue(error.message!!.contains("文件截断"))
        } finally { input.delete(); out.delete() }
    }

    @Test fun nonL2MetricIsRejected() {
        val out = File.createTempFile("atriidx-metric", ".bin")
        try { assertTrue(assertThrows(IllegalArgumentException::class.java) { FaissImport.convert(ByteArrayInputStream(iwFl(metric = 0)), out) }.message!!.contains("L2")) }
        finally { out.delete() }
    }
    @Test fun legacyIvSqFourccIsRejected() {
        val out = File.createTempFile("atriidx-ivsq", ".bin")
        try { assertTrue(assertThrows(IllegalArgumentException::class.java) { FaissImport.convert(ByteArrayInputStream("IvSQ".toByteArray(Charsets.US_ASCII)), out) }.message!!.contains("IvSQ")) }
        finally { out.delete() }
    }

    /** Small valid IVF-Flat/L2 fixture: d=8, ntotal=4, nlist=1, IxF2, ilar/full. */
    private fun iwFl(d: Int = 8, ntotal: Int = 4, metric: Int = 1, nlist: Int = 1): ByteArray {
        val out = ByteArrayOutputStream()
        fun i32(v: Int) { out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()) }
        fun i64(v: Long) { out.write(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(v).array()) }
        fun f32(v: Float) { out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(v).array()) }
        out.write("IwFl".toByteArray(Charsets.US_ASCII))
        i32(d); i64(ntotal.toLong()); i64(0); i64(0); out.write(1); i32(metric)
        i64(nlist.toLong()); i64(0)
        out.write("IxF2".toByteArray(Charsets.US_ASCII))
        i32(d); i64((nlist * d).toLong()); i64(0); i64(0); out.write(1); i32(1)
        i64((nlist * d).toLong())
        repeat(nlist * d) { f32(it.toFloat()) }
        out.write(1); i64(0)
        out.write("ilar".toByteArray(Charsets.US_ASCII)); i64(nlist.toLong()); i64((d * 4).toLong())
        out.write("full".toByteArray(Charsets.US_ASCII)); i64(nlist.toLong())
        val sizes = IntArray(nlist) { ntotal / nlist }; sizes.forEach { i64(it.toLong()) }
        for (li in 0 until nlist) {
            repeat(sizes[li]) { repeat(d) { j -> f32((li + j).toFloat()) } }
            repeat(sizes[li]) { i64(it.toLong()) }
        }
        return out.toByteArray()
    }
}
