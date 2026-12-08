package com.rvc.app.pthimport

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File

class IndexConvertTest {
    @Test fun singleVoicePassesThrough() { assertEquals("mira", IndexConvert.pickVoice("any.index", listOf("mira"))) }
    @Test fun longestVoiceMatchWins() { assertEquals("mira_blue", IndexConvert.pickVoice("MIRA_BLUE_v2.index", listOf("mira", "mira_blue"))) }
    @Test fun unmatchedVoiceReturnsNull() { assertNull(IndexConvert.pickVoice("other.index", listOf("mira", "luna"))) }
    @Test fun shortNamesAreNotSubstringMatched() { assertNull(IndexConvert.pickVoice("ab.index", listOf("a", "b"))) }
    @Test fun cappedKeepNeverExceedsBudget() { assertTrue(FaissImport.maxKeep(768, 768L * 4 * 10) <= 10) }
    @Test fun invalidIndexHeaderRejected() { val f = File.createTempFile("bad-index", ".index"); try { f.writeBytes(ByteArray(4)); assertThrows(IllegalArgumentException::class.java) { FaissImport.convert(ByteArrayInputStream(f.readBytes()), File(f.parentFile, "out")) } } finally { f.delete(); File(f.parentFile, "out").delete() } }
}
