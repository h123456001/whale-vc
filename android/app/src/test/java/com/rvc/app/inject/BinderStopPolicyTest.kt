package com.rvc.app.inject

import org.junit.Assert.*
import org.junit.Test

class BinderStopPolicyTest {
    @Test fun staleGenerationMustNotStopWhenSuccessorOwnsLifecycle() {
        assertFalse(BinderStopPolicy.shouldStopCapturedBinder(generation = 1, activeOwner = 2, binderStillSame = true))
    }

    @Test fun releasedOwnerAllowsStoppingItsOwnCapturedBinder() {
        assertTrue(BinderStopPolicy.shouldStopCapturedBinder(generation = 1, activeOwner = 0, binderStillSame = true))
    }

    @Test fun binderReplacementOrInvalidGenerationBlocksStop() {
        assertFalse(BinderStopPolicy.shouldStopCapturedBinder(generation = 1, activeOwner = 0, binderStillSame = false))
        assertFalse(BinderStopPolicy.shouldStopCapturedBinder(generation = 0, activeOwner = 0, binderStillSame = true))
    }
}
