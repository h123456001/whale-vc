package com.rvc.app.nativeengine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class HubertDimensionResolutionTest {
    @Test fun rvcV1UsesHubertDyn8Feat9WhenAvailable() {
        assertEquals(256, resolveHubertDim(256, mapOf("feat" to 768, "feat9" to 256), hasV1HeadFile = false))
    }

    @Test fun rvcV1WithoutFeat9AndWithoutDedicatedHeadFailsClearly() {
        val error = assertThrows(NativeEngineException::class.java) {
            resolveHubertDim(256, mapOf("feat" to 768), hasV1HeadFile = false)
        }
        assertEquals(true, error.message!!.contains("feat9"))
        assertEquals(true, error.message!!.contains("256"))
    }
}
