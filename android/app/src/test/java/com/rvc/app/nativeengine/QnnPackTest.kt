package com.rvc.app.nativeengine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * QnnPack 的纯文件逻辑单测：SoC→架构归一化、组件 SHA 校验、安装判定、目录选择与降级。
 * 不触碰网络与下载路径（download 需要真实镜像）。
 */
class QnnPackTest {

    @Test
    fun `arch of normalises soc suffixes and rejects unknown socs`() {
        assertEquals("V75", QnnPack.archOf("SM8650"))
        assertEquals("V75", QnnPack.archOf("SM8650-AB"))
        assertEquals("V79", QnnPack.archOf("SM8750P"))
        assertEquals("V81", QnnPack.archOf("SM8850"))
        assertNull(QnnPack.archOf("MT6991"))
        assertNull(QnnPack.archOf(null))
        assertNull(QnnPack.archOf("   "))
    }

    @Test
    fun `verify files reports the tampered component and accepts a clean set`() {
        val dir = java.nio.file.Files.createTempDirectory("qnn-verify-").toFile()
        try {
            val names = listOf("libQnnSystem.so", "libQnnHtp.so", "libQnnHtpPrepare.so")
            names.forEach { File(dir, it).writeBytes(byteArrayOf(1, 2, 3)) }
            val hashes: Map<String, String?> = names.associateWith { QnnPack.sha256(File(dir, it)) }

            assertNull(QnnPack.verifyFiles(dir, names, hashes))

            File(dir, "libQnnHtp.so").writeBytes(byteArrayOf(9, 9, 9))
            val problem = QnnPack.verifyFiles(dir, names, hashes)
            assertNotNull(problem)
            assertTrue(problem.orEmpty(), problem.orEmpty().contains("libQnnHtp.so"))
            assertTrue(problem.orEmpty(), problem.orEmpty().contains("校验不符"))

            File(dir, "libQnnHtp.so").writeBytes(byteArrayOf(1, 2, 3)) // 复原，避免掩盖后面的缺文件判定
            File(dir, "libQnnHtpPrepare.so").delete()
            val missing = QnnPack.verifyFiles(dir, names, hashes)
            assertTrue(missing.orEmpty(), missing.orEmpty().contains("缺少"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `installed requires the marker and all five libraries`() {
        val dir = java.nio.file.Files.createTempDirectory("qnn-installed-").toFile()
        try {
            val arch = "V75"
            val all = QnnPack.files(arch)
            assertEquals(5, all.size)
            assertTrue(all.contains("libQnnHtpPrepare.so"))
            assertTrue(all.contains("libQnnHtpV75Skel.so"))

            File(dir, "ok.txt").writeText("ok")
            all.take(4).forEach { File(dir, it).writeBytes(byteArrayOf(1)) }
            assertFalse(QnnPack.installed(dir, arch))
            assertNull(QnnPack.installedDir(listOf(dir), arch))

            File(dir, all[4]).writeBytes(byteArrayOf(1))
            assertTrue(QnnPack.installed(dir, arch))
            assertEquals(dir, QnnPack.installedDir(listOf(dir), arch))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `pick dir falls back to the internal dir and then throws the primary reason`() {
        val base = java.nio.file.Files.createTempDirectory("qnn-pick-").toFile()
        try {
            val blocker = File(base, "blocker").apply { writeText("not a directory") }
            val primary = File(blocker, "primary")
            val fallback = File(base, "fallback")

            val chosen = QnnPack.pickDir(primary, fallback, recreate = {})
            assertEquals(fallback, chosen)
            assertTrue(fallback.isDirectory)

            val badFallback = File(blocker, "fallback")
            val ex = assertThrows(QnnPack.DirUnavailable::class.java) {
                QnnPack.pickDir(primary, badFallback, recreate = {})
            }
            assertEquals(primary, ex.dir)
            assertFalse(ex.gone)
        } finally {
            base.deleteRecursively()
        }
    }
}
