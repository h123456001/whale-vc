package com.rvc.app.pthimport

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class MiniZipTest {
    private fun zip(method: Int): File {
        val f = File.createTempFile("minizip", ".zip")
        ZipOutputStream(f.outputStream()).use { z ->
            val e = ZipEntry("sample"); e.method = method
            if (method == ZipEntry.STORED) { val b = "whale-data".toByteArray(); e.size = b.size.toLong(); e.compressedSize = b.size.toLong(); val crc = java.util.zip.CRC32(); crc.update(b); e.crc = crc.value }
            z.putNextEntry(e); z.write("whale-data".toByteArray()); z.closeEntry()
        }
        return f
    }
    @Test fun readsStoredEntry() { val f = zip(ZipEntry.STORED); try { MiniZip(f).use { assertEquals("whale-data", String(it.read("sample"))) } } finally { f.delete() } }
    @Test fun readsDeflateEntry() { val f = zip(ZipEntry.DEFLATED); try { MiniZip(f).use { assertEquals("whale-data", String(it.read("sample"))) } } finally { f.delete() } }
    @Test fun streamedAndWholeEntryMatch() { val f = zip(ZipEntry.DEFLATED); try { MiniZip(f).use { z -> assertArrayEquals(z.read("sample"), z.openStream("sample").use { it.readBytes() }) } } finally { f.delete() } }
    @Test fun entryLimitIsTwoGiB() { assertEquals(2L * 1024 * 1024 * 1024, MiniZip.MAX_ENTRY_BYTES) }
}
