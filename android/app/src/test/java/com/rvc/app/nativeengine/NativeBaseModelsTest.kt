package com.rvc.app.nativeengine

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.rvc.app.pthimport.ModelCheck
import java.io.ByteArrayInputStream
import java.io.File

class NativeBaseModelsTest {
    private fun tempDir(): File = File(System.getProperty("java.io.tmpdir"), "native-base-${System.nanoTime()}").apply { mkdirs() }

    /** Protobuf-valid ModelProto with ir_version and empty GraphProto; pad using empty opset messages. */
    private fun minimalOnnx(): ByteArray {
        val bytes = ArrayList<Byte>()
        bytes += 0x08.toByte(); bytes += 0x08.toByte() // ir_version = 1
        bytes += 0x3a.toByte(); bytes += 0x02.toByte(); bytes += 0x08.toByte(); bytes += 0x00.toByte() // graph { node {} }
        while (bytes.size < 1100) { bytes += 0x12.toByte(); bytes += 0x00.toByte() } // empty opset_import messages
        return bytes.toByteArray()
    }

    @Test fun nativeModelStoreResolvesAliasesAndPrefersStandardNames() {
        val root = tempDir()
        try {
            val models = NativeModelStore.nativeModelsDir(root).apply { mkdirs() }
            File(models, "hubert_dyn8.onnx").writeBytes(byteArrayOf(1))
            File(models, "hubert.onnx").writeBytes(byteArrayOf(2))
            File(models, "rmvpe_q8.onnx").writeBytes(byteArrayOf(3))
            File(models, "fcpe_q8.onnx").writeBytes(byteArrayOf(4))
            val store = NativeModelStore()
            assertEquals("hubert.onnx", store.resolveHubert(root)?.name)
            assertEquals("rmvpe_q8.onnx", store.resolveRmvpe(root)?.name)
            assertEquals("fcpe_q8.onnx", store.resolveFcpe(root)?.name)
            assertEquals(models.canonicalFile, NativeModelStore.nativeModelsDir(root).canonicalFile)
        } finally { root.deleteRecursively() }
    }

    @Test fun invalidOnnxIsRejectedAndPartRemovedWithoutReplacingExistingTarget() {
        val root = tempDir()
        try {
            val target = File(NativeModelStore.nativeModelsDir(root).apply { mkdirs() }, NativeBaseModels.Kind.HUBERT.targetName)
            val original = minimalOnnx()
            target.writeBytes(original)
            val error = org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
                NativeBaseModels.installFromStream(root, NativeBaseModels.Kind.HUBERT, ByteArrayInputStream(ByteArray(1200)))
            }
            assertTrue(error.message!!.contains("ONNX 模型校验失败"))
            assertArrayEquals(original, target.readBytes())
            assertFalse(File(target.parentFile, target.name + ".part").exists())
        } finally { root.deleteRecursively() }
    }

    @Test fun localImportStopsAtConfiguredByteLimitAndRemovesPart() {
        val root = tempDir()
        try {
            val error = org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
                NativeBaseModels.installFromStream(root, NativeBaseModels.Kind.FCPE, ByteArrayInputStream(minimalOnnx()), maxBytes = 64)
            }
            assertTrue(error.message!!.contains("导入上限"))
            val target = File(NativeModelStore.nativeModelsDir(root), NativeBaseModels.Kind.FCPE.targetName)
            assertFalse(target.exists())
            assertFalse(File(target.parentFile, target.name + ".part").exists())
        } finally { root.deleteRecursively() }
    }

    @Test fun validOnnxIsInstalledFromStreamAndAtomicallyMatchesBytes() {
        val root = tempDir()
        try {
            val expected = minimalOnnx()
            val installed = NativeBaseModels.installFromStream(root, NativeBaseModels.Kind.RMVPE, ByteArrayInputStream(expected))
            assertTrue(installed.isFile)
            assertEquals("rmvpe.onnx", installed.name)
            assertArrayEquals(expected, installed.readBytes())
            assertTrue(ModelCheck.onnxProblem(installed) == null)
            assertFalse(File(installed.parentFile, installed.name + ".part").exists())
        } finally { root.deleteRecursively() }
    }
}
