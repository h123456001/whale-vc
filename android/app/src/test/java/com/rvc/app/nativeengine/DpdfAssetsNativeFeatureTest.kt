/* Copyright (C) 2026 WhaleVC contributors; SPDX-License-Identifier: GPL-3.0-only */
package com.rvc.app.nativeengine

import java.io.File
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class DpdfAssetsNativeFeatureTest {
    @Test fun modelFilenameMatchesHighResolution48KhzExport() {
        assertEquals("dpdfnet2_48khz_hr.onnx", DpdfAssets.FILE_NAME)
    }

    @Test fun modelSizeConstantMatchesPublishedAsset() {
        assertEquals(10_596_848L, DpdfAssets.SIZE)
    }

    @Test fun modelSha256ConstantHasExpectedDigest() {
        assertEquals("0b399f8a58dc4d70d8cd97541f5c39869406145193b957d00a03b66070944928", DpdfAssets.SHA256)
    }

    @Test fun modelUrlUsesHttpsAndExpectedReleaseAssetPath() {
        assertTrue(DpdfAssets.URL.startsWith("https://"))
        assertTrue(DpdfAssets.URL.endsWith("/dpdfnet2_48khz_hr.onnx"))
    }

    @Test fun stateOutputAllowsSymbolicModelDimensionButValidatesRuntimeShape() {
        val state = longArrayOf(56_436L)
        assertTrue(isCompatibleStateOutputShape(state, longArrayOf(-1L)))
        assertTrue(isCompatibleStateOutputShape(state, state.copyOf()))
        assertFalse(isCompatibleStateOutputShape(state, longArrayOf(56_435L)))
        assertFalse(isCompatibleStateOutputShape(state, longArrayOf(56_436L, 1L)))
        assertFalse(isCompatibleStateOutputShape(longArrayOf(-1L), longArrayOf(-1L)))
    }

    @Test fun modelTargetIsStoredUnderModelsDirectory() {
        val files = Files.createTempDirectory("dpdf-assets-test").toFile()
        try {
            assertEquals(File(File(files, "models"), DpdfAssets.FILE_NAME), DpdfAssets.target(files))
        } finally {
            files.deleteRecursively()
        }
    }

    @Test fun missingModelFileIsNotVerified() {
        val root = Files.createTempDirectory("dpdf-missing-test").toFile()
        try {
            assertFalse(DpdfAssets.isVerified(File(root, DpdfAssets.FILE_NAME)))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun wrongSizedModelIsRejectedBeforeDigestValidation() {
        val file = File.createTempFile("dpdf-wrong-size", ".onnx")
        try {
            file.writeText("not an ONNX model")
            assertFalse(DpdfAssets.isVerified(file))
        } finally {
            file.delete()
        }
    }
}
