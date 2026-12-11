package com.rvc.app.nativeengine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DpdfExperimentPolicyTest {
    @Test fun cannotChangeModelWhilePreviewIsRunning() {
        assertFalse(DpdfExperimentPolicy.canChangeModel(previewRunning = true))
    }

    @Test fun canChangeModelWhilePreviewIsStopped() {
        assertTrue(DpdfExperimentPolicy.canChangeModel(previewRunning = false))
    }

    @Test fun enablingIsRejectedDuringPreview() {
        assertFalse(DpdfExperimentPolicy.canEnable(previewRunning = true, modelVerified = true))
    }

    @Test fun enablingRequiresVerifiedModel() {
        assertFalse(DpdfExperimentPolicy.canEnable(previewRunning = false, modelVerified = false))
    }

    @Test fun enablingAllowedOnlyWithStoppedPreviewAndVerifiedModel() {
        assertTrue(DpdfExperimentPolicy.canEnable(previewRunning = false, modelVerified = true))
    }
}
