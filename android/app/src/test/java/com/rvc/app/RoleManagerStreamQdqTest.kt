package com.rvc.app

import com.rvc.app.pthimport.PthInstall
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

class RoleManagerStreamQdqTest {
    private fun tempDir(prefix: String): File = Files.createTempDirectory(prefix).toFile()
    private fun writeRole(dir: File, id: String, includeStd: Boolean = true, includeB50: Boolean = true) {
        dir.mkdirs()
        File(dir, "manifest.json").writeText(JSONObject().put("model_id", id).put("runtime", "stream-qdq")
            .put("generator", "${id}_stream_qdq.onnx").put("generator_b50", "${id}_stream_b50_qdq.onnx").toString())
        if (includeStd) File(dir, "${id}_stream_qdq.onnx").writeBytes(byteArrayOf(1, 2, 3))
        if (includeB50) File(dir, "${id}_stream_b50_qdq.onnx").writeBytes(byteArrayOf(4, 5, 6))
    }

    @Test fun singleStdTierPublishesOnlyItsManifestEntryAndHash() {
        val filesDir = tempDir("role-single-std")
        try {
            val stage = File(RoleManager.rolesDir(filesDir), ".pth-stage-fast").apply { mkdirs() }
            val std = File(stage, "fast_stream_qdq.onnx").apply { writeBytes(byteArrayOf(1, 2, 3)) }
            RoleManager.registerImportedRole(filesDir, "fast", std, null, null, 48000, "v2", true)
            val dest = File(RoleManager.rolesDir(filesDir), "fast")
            val manifest = JSONObject(File(dest, "manifest.json").readText())
            assertEquals("fast_stream_qdq.onnx", manifest.getString("generator"))
            assertFalse(manifest.has("generator_b50"))
            assertEquals(1, manifest.getJSONArray("files").length())
            assertTrue(ModelIntegrity.missing(dest).isEmpty())
        } finally { filesDir.deleteRecursively() }
    }

    @Test fun singleB50TierPublishesOnlyItsManifestEntryAndHash() {
        val filesDir = tempDir("role-single-b50")
        try {
            val stage = File(RoleManager.rolesDir(filesDir), ".pth-stage-fast").apply { mkdirs() }
            val b50 = File(stage, "fast_stream_b50_qdq.onnx").apply { writeBytes(byteArrayOf(4, 5, 6)) }
            RoleManager.registerImportedRole(filesDir, "fast", null, b50, null, 48000, "v2", true)
            val dest = File(RoleManager.rolesDir(filesDir), "fast")
            val manifest = JSONObject(File(dest, "manifest.json").readText())
            assertFalse(manifest.has("generator"))
            assertEquals("fast_stream_b50_qdq.onnx", manifest.getString("generator_b50"))
            assertEquals(1, manifest.getJSONArray("files").length())
        } finally { filesDir.deleteRecursively() }
    }

    @Test fun singleTierRegistrationRejectsNoGenerators() {
        val filesDir = tempDir("role-zero-tier")
        try {
            val roles = RoleManager.rolesDir(filesDir)
            assertThrows(IllegalArgumentException::class.java) {
                RoleManager.registerImportedRole(filesDir, "empty", null, null, null, 48000, "v2", true)
            }
            assertFalse(File(roles, "empty").exists())
        } finally { filesDir.deleteRecursively() }
    }

    @Test fun importedRolePublishesManifestWithHashesAndMovesStage() {
        val filesDir = tempDir("role-import")
        try {
            val roles = RoleManager.rolesDir(filesDir)
            val stage = File(roles, ".pth-stage-mira-${System.currentTimeMillis()}").apply { mkdirs() }
            val std = File(stage, "mira_stream_qdq.onnx").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
            val b50 = File(stage, "mira_stream_b50_qdq.onnx").apply { writeBytes(byteArrayOf(5, 6, 7, 8)) }
            assertEquals("mira", RoleManager.registerImportedRole(filesDir, "mira", std, b50, null, 40000, "v2"))
            val dest = File(roles, "mira")
            assertFalse(stage.exists())
            val manifest = JSONObject(File(dest, "manifest.json").readText())
            assertEquals("stream-qdq", manifest.getString("runtime"))
            val hashes = manifest.getJSONArray("files")
            assertEquals(2, hashes.length())
            for (i in 0 until hashes.length()) assertTrue(hashes.getJSONObject(i).getString("sha256").matches(Regex("[0-9a-f]{64}")))
            assertTrue(ModelIntegrity.isComplete(dest))
        } finally { filesDir.deleteRecursively() }
    }

    @Test fun completeStreamRoleHasNoMissingFilesOrReason() {
        val dir = tempDir("role-complete")
        try { writeRole(dir, "mira"); assertTrue(ModelIntegrity.missing(dir).isEmpty()); assertNull(ModelIntegrity.reason(dir)) }
        finally { dir.deleteRecursively() }
    }

    @Test fun missingStandardRoleUsesStreamSpecificReason() {
        val dir = tempDir("role-no-std")
        try {
            writeRole(dir, "mira", includeStd = false)
            val reason = ModelIntegrity.reason(dir)!!
            assertTrue(reason.contains("标准档")); assertFalse(reason.contains("hutao.onnx"))
        } finally { dir.deleteRecursively() }
    }

    @Test fun missingB50RoleUsesStreamSpecificReason() {
        val dir = tempDir("role-no-b50")
        try {
            writeRole(dir, "mira", includeB50 = false)
            val reason = ModelIntegrity.reason(dir)!!
            assertTrue(reason.contains("省电档")); assertFalse(reason.contains("hutao.onnx"))
        } finally { dir.deleteRecursively() }
    }

    @Test fun recoveryRemovesOldStageAndResumesCommittedReadyDirectory() {
        val roles = tempDir("role-recover")
        try {
            val stale = File(roles, ".pth-stage-mira-abandoned").apply { mkdirs(); File(this, "partial").writeText("x") }
            stale.setLastModified(System.currentTimeMillis() - 48L * 60 * 60 * 1000)
            val ready = File(roles, ".pth-ready").apply { mkdirs() }
            File(ready, "voice").writeText("mira")
            File(ready, "mira_stream_qdq.onnx").writeBytes(byteArrayOf(1))
            File(ready, "mira_stream_b50_qdq.onnx").writeBytes(byteArrayOf(2))
            File(ready, "manifest.json").writeText(JSONObject().put("model_id", "mira").put("generator", "mira_stream_qdq.onnx").put("generator_b50", "mira_stream_b50_qdq.onnx").toString())
            PthInstall.recover(roles)
            assertFalse(stale.exists())
            assertFalse(ready.exists())
            assertTrue(File(roles, "mira/manifest.json").isFile)
            assertTrue(File(roles, "mira/mira_stream_qdq.onnx").isFile)
            assertTrue(File(roles, "mira/mira_stream_b50_qdq.onnx").isFile)
        } finally { roles.deleteRecursively() }
    }
}
