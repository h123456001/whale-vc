package com.rvc.app.nativeengine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * M2 导出的 stream-qdq 角色包解析单测（StreamQdqRole）。
 *
 * 契约：目录名 == manifest.model_id，runtime == "stream-qdq"，sr ∈ {32000,40000,48000}，
 * rvc_version ∈ 1..2，files[] 逐项 {name, sha256}，生成器双档必须存在且在 files[] 中，
 * _stream_index.bin 可选（manifest 有 "index" 键时则必须存在）。
 */
class StreamQdqRoleTest {

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    /**
     * 造一个临时角色包。返回 (root, roles/<vid>)，root 用于 finally 清理。
     */
    private fun newRole(
        vid: String,
        runtime: String = "stream-qdq",
        modelId: String? = null,
        rvcVersion: Any = 2,
        includeStd: Boolean = true,
        includeB50: Boolean = true,
        includeIndex: Boolean = false,
    ): Pair<File, File> {
        val root = java.nio.file.Files.createTempDirectory("role-$vid-").toFile()
        val dir = File(root, vid).apply { mkdirs() }

        val stdName = "${vid}_stream_qdq.onnx"
        val b50Name = "${vid}_stream_b50_qdq.onnx"
        val idxName = "${vid}_stream_index.bin"
        val stdBytes = byteArrayOf(1, 2, 3)
        val b50Bytes = byteArrayOf(4, 5, 6)
        val idxBytes = byteArrayOf(7, 8, 9)

        if (includeStd) File(dir, stdName).writeBytes(stdBytes)
        if (includeB50) File(dir, b50Name).writeBytes(b50Bytes)
        if (includeIndex) File(dir, idxName).writeBytes(idxBytes)

        val files = JSONArray()
        if (includeStd) {
            files.put(JSONObject().put("name", stdName).put("sha256", sha256Hex(stdBytes)))
        }
        if (includeB50) {
            files.put(JSONObject().put("name", b50Name).put("sha256", sha256Hex(b50Bytes)))
        }
        if (includeIndex) {
            files.put(JSONObject().put("name", idxName).put("sha256", sha256Hex(idxBytes)))
        }

        val manifest = JSONObject()
            .put("model_id", modelId ?: vid)
            .put("runtime", runtime)
            .put("sr", 48000)
            .put("rvc_version", rvcVersion)
            .put("files", files)
        if (includeStd) manifest.put("generator", stdName)
        if (includeB50) manifest.put("generator_b50", b50Name)
        if (includeIndex) manifest.put("index", idxName)
        File(dir, "manifest.json").writeText(manifest.toString(), Charsets.UTF_8)
        return root to dir
    }

    @Test
    fun `single std generator is verified and reused for power save tier`() {
        val (root, dir) = newRole("single_std", includeStd = true, includeB50 = false)
        try {
            val role = StreamQdqRole.open(dir)
            assertEquals("single_std_stream_qdq.onnx", role.generatorFor(NativeEngineConfig.Tier.STANDARD).name)
            assertEquals(role.generatorFor(NativeEngineConfig.Tier.STANDARD), role.generatorFor(NativeEngineConfig.Tier.POWER_SAVE))
        } finally { root.deleteRecursively() }
    }

    @Test
    fun `single b50 generator is verified and reused for standard tier`() {
        val (root, dir) = newRole("single_b50", includeStd = false, includeB50 = true)
        try {
            val role = StreamQdqRole.open(dir)
            assertEquals("single_b50_stream_b50_qdq.onnx", role.generatorFor(NativeEngineConfig.Tier.POWER_SAVE).name)
            assertEquals(role.generatorFor(NativeEngineConfig.Tier.POWER_SAVE), role.generatorFor(NativeEngineConfig.Tier.STANDARD))
        } finally { root.deleteRecursively() }
    }

    @Test
    fun `single generator must still be listed in sha manifest`() {
        val (root, dir) = newRole("single_unsigned", includeStd = true, includeB50 = false)
        try {
            val manifest = JSONObject(File(dir, "manifest.json").readText())
            manifest.put("files", JSONArray())
            File(dir, "manifest.json").writeText(manifest.toString())
            assertThrows(StreamQdqRoleException::class.java) { StreamQdqRole.open(dir) }
        } finally { root.deleteRecursively() }
    }

    @Test
    fun `single generator file missing remains rejected`() {
        val (root, dir) = newRole("single_missing", includeStd = true, includeB50 = false)
        try {
            File(dir, "single_missing_stream_qdq.onnx").delete()
            assertThrows(StreamQdqRoleException::class.java) { StreamQdqRole.open(dir) }
        } finally { root.deleteRecursively() }
    }

    @Test
    fun `manifest declaring no generators is rejected`() {
        val (root, dir) = newRole("no_generator", includeStd = false, includeB50 = false)
        try { assertThrows(StreamQdqRoleException::class.java) { StreamQdqRole.open(dir) } }
        finally { root.deleteRecursively() }
    }

    @Test
    fun `open accepts a complete package and resolves both generator tiers`() {
        val (root, dir) = newRole("mira", includeIndex = true)
        try {
            val role = StreamQdqRole.open(dir)
            assertEquals("mira", role.vid)
            assertEquals(48000, role.sr)
            assertEquals(2, role.version)
            assertEquals(768, role.embHint)
            assertNotNull(role.indexBin)

            val std = role.generatorFor(NativeEngineConfig.Tier.STANDARD)
            val b50 = role.generatorFor(NativeEngineConfig.Tier.POWER_SAVE)
            assertTrue(std.name.endsWith("_stream_qdq.onnx"))
            assertTrue(b50.name.endsWith("_stream_b50_qdq.onnx"))
            assertEquals("mira_stream_qdq.onnx", std.name)
            assertEquals("mira_stream_b50_qdq.onnx", b50.name)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `open rejects a package whose runtime is not stream qdq`() {
        val (root, dir) = newRole("mira", runtime = "hutao")
        try {
            val ex = assertThrows(StreamQdqRoleException::class.java) { StreamQdqRole.open(dir) }
            assertTrue(ex.message.orEmpty(), ex.message.orEmpty().contains("stream-qdq"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `open rejects a tampered generator hash`() {
        val (root, dir) = newRole("mira")
        try {
            File(dir, "mira_stream_qdq.onnx").writeBytes(byteArrayOf(9, 9))
            val ex = assertThrows(StreamQdqRoleException::class.java) { StreamQdqRole.open(dir) }
            assertTrue(ex.message.orEmpty(), ex.message.orEmpty().contains("SHA-256"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `open supports a package with a single std generator and tier fallback`() {
        val (root, dir) = newRole("mira", includeB50 = false)
        try {
            val role = StreamQdqRole.open(dir)
            assertEquals(role.generatorFor(NativeEngineConfig.Tier.STANDARD), role.generatorFor(NativeEngineConfig.Tier.POWER_SAVE))
        } finally { root.deleteRecursively() }
    }

    @Test
    fun `generator tier lookup fails when the file disappears after open`() {
        val (root, dir) = newRole("mira")
        try {
            val role = StreamQdqRole.open(dir)
            File(dir, "mira_stream_b50_qdq.onnx").delete()
            assertEquals(role.generatorFor(NativeEngineConfig.Tier.STANDARD),role.generatorFor(NativeEngineConfig.Tier.POWER_SAVE))
            assertTrue(role.generatorFor(NativeEngineConfig.Tier.STANDARD).isFile)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `open rejects a manifest model id that differs from the directory name`() {
        val (root, dir) = newRole("mira", modelId = "other")
        try {
            val ex = assertThrows(StreamQdqRoleException::class.java) { StreamQdqRole.open(dir) }
            assertTrue(ex.message.orEmpty(), ex.message.orEmpty().contains("不一致"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `open allows a package without the optional index`() {
        val (root, dir) = newRole("mira", includeIndex = false)
        try {
            val role = StreamQdqRole.open(dir)
            assertNull(role.indexBin)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `open parses rvc version string and number forms`() {
        val (root1, dir1) = newRole("v1role", rvcVersion = "v1")
        try {
            val v1 = StreamQdqRole.open(dir1)
            assertEquals(1, v1.version)
            assertEquals(256, v1.embHint)
        } finally {
            root1.deleteRecursively()
        }

        val (root2, dir2) = newRole("v2role", rvcVersion = 2)
        try {
            val v2 = StreamQdqRole.open(dir2)
            assertEquals(2, v2.version)
            assertEquals(768, v2.embHint)
        } finally {
            root2.deleteRecursively()
        }
    }

    @Test
    fun `open rejects an unsupported rvc version`() {
        val (root, dir) = newRole("mira", rvcVersion = 3)
        try {
            val ex = assertThrows(StreamQdqRoleException::class.java) { StreamQdqRole.open(dir) }
            assertTrue(ex.message.orEmpty(), ex.message.orEmpty().contains("rvc_version"))
        } finally {
            root.deleteRecursively()
        }
    }
}
