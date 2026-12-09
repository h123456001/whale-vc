package com.rvc.app.pthimport

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class MiniZipTest {
    private fun zip(method: Int, name: String = "sample", data: ByteArray = "whale-data".toByteArray()): File {
        val f = File.createTempFile("minizip", ".zip")
        ZipOutputStream(f.outputStream()).use { z ->
            val e = ZipEntry(name); e.method = method
            if (method == ZipEntry.STORED) { e.size = data.size.toLong(); e.compressedSize = data.size.toLong(); e.crc = CRC32().also { it.update(data) }.value }
            z.putNextEntry(e); z.write(data); z.closeEntry()
        }
        return f
    }
    private fun find(bytes: ByteArray, sig: Int): Int = (0 until bytes.size - 3).first { i ->
        ByteBuffer.wrap(bytes, i, 4).order(ByteOrder.LITTLE_ENDIAN).int == sig
    }

    @Test fun readsStoredEntry() { val f = zip(ZipEntry.STORED); try { MiniZip(f).use { assertEquals("whale-data", String(it.read("sample"))) } } finally { f.delete() } }
    @Test fun readsDeflateEntry() { val f = zip(ZipEntry.DEFLATED); try { MiniZip(f).use { assertEquals("whale-data", String(it.read("sample"))) } } finally { f.delete() } }
    @Test fun sixtyFourKChunkedStreamMatchesWholeEntry() {
        val data = ByteArray(173_111) { (it * 17).toByte() }; val f = zip(ZipEntry.DEFLATED, data = data)
        try { MiniZip(f).use { z -> assertArrayEquals(data, z.openStream("sample").use { it.readBytes() }); assertArrayEquals(data, z.read("sample")) } } finally { f.delete() }
    }
    @Test fun forgedDeflateExpansionIsStoppedAtActualOutputLimit() {
        val expanded = ByteArray(256 * 1024)
        val f = zip(ZipEntry.DEFLATED, name = "archive/data.pkl", data = expanded)
        try {
            val b = f.readBytes(); val cd = find(b, 0x02014b50)
            ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).putInt(cd + 24, 16); f.writeBytes(b)
            MiniZip(f).use { z ->
                val bounded = assertThrows(IllegalArgumentException::class.java) { z.readBounded("archive/data.pkl", 64) }
                assertTrue(bounded.message!!.contains("超过"))
                val streamed = assertThrows(IllegalArgumentException::class.java) { z.openStream("archive/data.pkl").use { it.readBytes() } }
                assertTrue(streamed.message!!.contains("超过"))
            }
        } finally { f.delete() }
    }

    @Test fun declaredDeflateSizeLargerThanActualIsRejectedAtEof() {
        val f = zip(ZipEntry.DEFLATED, data = ByteArray(10) { it.toByte() })
        try {
            val b = f.readBytes(); val cd = find(b, 0x02014b50)
            ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).putInt(cd + 24, 1000); f.writeBytes(b)
            MiniZip(f).use { z ->
                val error = assertThrows(IllegalArgumentException::class.java) { z.readBounded("sample", 2048) }
                assertTrue(error.message!!.contains("实际解压大小与声明不符"))
            }
        } finally { f.delete() }
    }

    @Test fun unsupportedMethodNineFailsBeforeReadingPayload() {
        val f = zip(ZipEntry.DEFLATED); try {
            val b = f.readBytes(); val local = find(b, 0x04034b50); val cd = find(b, 0x02014b50)
            ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).putShort(local + 8, 9); ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).putShort(cd + 10, 9); f.writeBytes(b)
            MiniZip(f).use { z ->
                assertTrue(assertThrows(IllegalArgumentException::class.java) { z.openStream("sample") }.message!!.contains("不支持的压缩方式"))
                assertTrue(assertThrows(IllegalArgumentException::class.java) { z.read("sample") }.message!!.contains("不支持的压缩方式"))
            }
        } finally { f.delete() }
    }
    @Test fun forgedTwoGiBPlusOneEntryIsRejectedAtOpenStreamBoundary() {
        val f = zip(ZipEntry.DEFLATED); try {
            val b = f.readBytes(); val cd = find(b, 0x02014b50)
            ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).putInt(cd + 24, Int.MIN_VALUE + 1); f.writeBytes(b)
            MiniZip(f).use { z -> assertTrue(assertThrows(IllegalArgumentException::class.java) { z.openStream("sample") }.message!!.contains("2 GiB")) }
        } finally { f.delete() }
    }
}
