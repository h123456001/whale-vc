package com.rvc.app.pthimport

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PthImportTest {
    @Test fun parsePlanAcceptsRows() { assertEquals(1, PthImport.parsePlan("R\tw\tw\tcopy\t2,2").rows.size) }
    @Test fun parsePlanKeepsWeightRow() { assertEquals('W', PthImport.parsePlan("W\tw\t1").rows.single().kind) }
    @Test fun parsePlanKeepsBiasRow() { assertEquals('B', PthImport.parsePlan("B\tb\tact\tw").rows.single().kind) }
    @Test fun parsePlanKeepsActivationRow() { assertEquals('A', PthImport.parsePlan("A\ta").rows.single().kind) }
    @Test fun parsePlanKeepsF32Row() { assertEquals('F', PthImport.parsePlan("F\tw").rows.single().kind) }
    @Test fun parsePlanIgnoresUnrelatedLines() { assertTrue(PthImport.parsePlan("header").rows.isEmpty()) }
    @Test fun malformedRecipeRowRejected() { assertThrows(IllegalArgumentException::class.java) { PthImport.parsePlan("R\tw") } }
    @Test fun malformedWeightAxisRejected() { assertThrows(IllegalArgumentException::class.java) { PthImport.parsePlan("W\tw\tx") } }
    @Test fun preservesTensorDims() { assertEquals(listOf(2, 3), PthImport.parsePlan("R\tw\tw\tcopy\t2,3").rows.single().dims) }
    @Test fun parsesTransposeAlgorithm() { assertEquals("T", PthImport.parsePlan("R\tw\tw\tT\t3,2").rows.single().algo) }
    @Test fun parsesRow0Algorithm() { assertEquals("row0", PthImport.parsePlan("R\tw\tw\trow0\t2").rows.single().algo) }
    @Test fun parsesWeightNormAlgorithm() { assertEquals("wn", PthImport.parsePlan("R\tw\tw\twn\t2").rows.single().algo) }
    @Test fun emptyDimsAreAllowedForScalar() { assertTrue(PthImport.parsePlan("R\tw\tw\tcopy\t").rows.single().dims.isEmpty()) }
    @Test fun floatCodeConstantIsStable() { assertEquals(1, PthImport.FLOAT) }
    @Test fun streamedChunkIs64KiB() { assertEquals(64 * 1024, PthImport.STREAM_CHUNK_BYTES) }
    @Test fun pickleRejectsUnknownOpcode() { assertThrows(IllegalArgumentException::class.java) { PthImport.Pickle.parse(byteArrayOf(0x80.toByte(), 5, 0x00, 0x2e)) } }
}
