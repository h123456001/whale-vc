package com.rvc.app

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class SharedDownloaderRangeTest {
    @Test fun changedBindingClearsLegacyPartMetaAndEverySegment() {
        val dir=java.nio.file.Files.createTempDirectory("range-binding").toFile()
        try {
            val part=File(dir,"model.part").apply{writeText("old single stream")}
            val meta=File(dir,"model.part-source").apply{writeText("old binding")}
            val segs=(0..3).map{File(dir,"model.seg$it").apply{writeText("segment")}}
            assertTrue(SharedDownloader.clearStaleRangeState("old","new",part,meta,segs))
            assertFalse(part.exists());assertFalse(meta.exists());assertTrue(segs.none{it.exists()})
        } finally {dir.deleteRecursively()}
    }
    @Test fun unchangedBindingPreservesResumablePartsAndSegments() {
        val dir=java.nio.file.Files.createTempDirectory("range-keep").toFile()
        try {
            val part=File(dir,"model.part").apply{writeText("partial")};val meta=File(dir,"model.part-source").apply{writeText("same")};val seg=File(dir,"model.seg0").apply{writeText("segment")}
            assertFalse(SharedDownloader.clearStaleRangeState("same","same",part,meta,listOf(seg)))
            assertTrue(part.exists());assertTrue(meta.exists());assertTrue(seg.exists())
        } finally {dir.deleteRecursively()}
    }
    @Test fun completeBoundPartFinalizesWithoutNeedingNetwork() {
        val dir=java.nio.file.Files.createTempDirectory("range-complete").toFile()
        try {
            val bytes=byteArrayOf(1,2,3,4);val digest=java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
            val part=File(dir,"model.part").apply{writeBytes(bytes)};val meta=File(dir,"model.part-source").apply{writeText("binding")};val dest=File(dir,"model.onnx")
            assertTrue(SharedDownloader.finishFromCompletePart(part,meta,dest,digest));assertArrayEquals(bytes,dest.readBytes());assertFalse(part.exists())
        } finally {dir.deleteRecursively()}
    }

    @Test fun rangeSegmentsMergeInOrderAndMatchWholeFileDigest() {
        val dir=java.nio.file.Files.createTempDirectory("range-merge").toFile()
        try {
            val a=File(dir,"a.seg").apply{writeBytes(byteArrayOf(1,2))};val b=File(dir,"b.seg").apply{writeBytes(byteArrayOf(3,4,5))};val part=File(dir,"out.part")
            assertTrue(SharedDownloader.mergeRangeSegments(part,listOf(a,b),5))
            assertArrayEquals(byteArrayOf(1,2,3,4,5),part.readBytes())
            val sha=java.security.MessageDigest.getInstance("SHA-256").digest(part.readBytes()).joinToString(""){"%02x".format(it)}
            assertEquals(sha,java.security.MessageDigest.getInstance("SHA-256").digest(byteArrayOf(1,2,3,4,5)).joinToString(""){"%02x".format(it)})
        } finally { dir.deleteRecursively() }
    }
    @Test fun rangeMergeRejectsTruncatedSegmentSet() {
        val dir=java.nio.file.Files.createTempDirectory("range-short").toFile()
        try { val part=File(dir,"out.part");val seg=File(dir,"one.seg").apply{writeBytes(byteArrayOf(1))};assertFalse(SharedDownloader.mergeRangeSegments(part,listOf(seg),2));assertFalse(part.exists()) }
        finally { dir.deleteRecursively() }
    }
    @Test fun rangeMergeRejectsOversizedSegmentSet() {
        val dir=java.nio.file.Files.createTempDirectory("range-long").toFile()
        try { val part=File(dir,"out.part");val seg=File(dir,"one.seg").apply{writeBytes(byteArrayOf(1,2,3))};assertFalse(SharedDownloader.mergeRangeSegments(part,listOf(seg),2));assertFalse(part.exists()) }
        finally { dir.deleteRecursively() }
    }

    @Test fun plansRequestedCountOfContiguousRanges() {
        val r=SharedDownloader.planRanges(1024L,4)
        assertEquals(4,r.size); assertEquals(0L,r.first().start); assertEquals(1023L,r.last().endInclusive)
        for(i in 1 until r.size) assertEquals(r[i-1].endInclusive+1,r[i].start)
    }
    @Test fun balancesRemainderWithoutLosingBytes() {
        val r=SharedDownloader.planRanges(101L,4)
        assertEquals(listOf(26L,25L,25L,25L),r.map{it.length})
        assertEquals(101L,r.sumOf{it.length})
    }
    @Test fun clampsConcurrencyToFourAndAtLeastTwo() {
        assertEquals(4,SharedDownloader.planRanges(4_194_304L,99).size)
        assertEquals(2,SharedDownloader.planRanges(4_194_304L,1).size)
    }
    @Test fun parseContentRangeStrictlyParsesOffsetsAndTotal() {
        assertEquals(SharedDownloader.ParsedContentRange(50,99,100),SharedDownloader.parseContentRange("bytes 50-99/100"))
        assertNull(SharedDownloader.parseContentRange("bytes */100"))
        assertNull(SharedDownloader.parseContentRange("bytes x-y/100"))
    }
    @Test fun rejectsContentRangeWithInvalidOrderingOrTotal() {
        assertNull(SharedDownloader.parseContentRange("bytes 10-9/100"))
        assertNull(SharedDownloader.parseContentRange("bytes 0-100/100"))
    }
    @Test fun rangeResponseRequiresStatusAndExactBounds() {
        assertTrue(SharedDownloader.acceptsRangeResponse(206,"bytes 100-199/500",100,199,500))
        assertFalse(SharedDownloader.acceptsRangeResponse(200,"bytes 100-199/500",100,199,500))
        assertFalse(SharedDownloader.acceptsRangeResponse(206,"bytes 99-199/500",100,199,500))
        assertFalse(SharedDownloader.acceptsRangeResponse(206,"bytes 100-199/501",100,199,500))
    }
    @Test fun rangeProbeMustReturnOneByteAndExactLength() {
        assertTrue(SharedDownloader.acceptsRangeResponse(206,"bytes 0-0/4194304",0,0,4194304))
        assertFalse(SharedDownloader.acceptsRangeResponse(206,"bytes 0-1/4194304",0,0,4194304))
    }
    @Test fun rangeSizeThresholdIsFourMiB() {
        assertEquals(4L*1024*1024,SharedDownloader.RANGE_MIN_SIZE)
        assertTrue(SharedDownloader.planRanges(SharedDownloader.RANGE_MIN_SIZE,4).sumOf{it.length}==SharedDownloader.RANGE_MIN_SIZE)
    }
}
