package com.rvc.app

import org.junit.Assert.*
import org.junit.Test

class DeviceGuardSuFallbackTest {
    @Test fun suExecCandidatesContinuePastNonzeroEvenWithOutput() {
        val attempts = mutableListOf<String>()
        val result = DeviceGuard.firstSuccessfulSuResult(listOf("su", "/system/bin/su", "/sbin/su")) { path ->
            attempts += path
            when (path) {
                "su" -> 1 to "permission denied"
                "/system/bin/su" -> 127 to "not found"
                else -> 0 to "uid=0(root) gid=0(root)"
            }
        }
        assertEquals(listOf("su", "/system/bin/su", "/sbin/su"), attempts)
        assertEquals(0, result.first)
        assertTrue(DeviceGuard.outputHasRootUid(result.second))
    }

    @Test fun suExecReturnsLastFailureOnlyAfterAllCandidatesFail() {
        val attempts = mutableListOf<String>()
        val result = DeviceGuard.firstSuccessfulSuResult(listOf("su", "/system/bin/su", "/sbin/su")) { path ->
            attempts += path
            1 to "failed:$path"
        }
        assertEquals(3, attempts.size)
        assertEquals(1, result.first)
        assertEquals("failed:/sbin/su", result.second)
    }

    @Test fun successfulNonRootIdOutputDoesNotPassRootValidation() {
        assertFalse(DeviceGuard.outputHasRootUid("uid=2000(shell) gid=2000(shell)"))
        assertFalse(DeviceGuard.outputHasRootUid("uid=10042(u0_a42) gid=10042"))
    }

    @Test fun uidZeroOutputPassesRootValidationOnlyWithUidField() {
        assertTrue(DeviceGuard.outputHasRootUid("uid=0(root) gid=0(root) groups=0(root)"))
        assertFalse(DeviceGuard.outputHasRootUid("root uid 0 not actual id format"))
    }

    @Test fun rootTypeRequiresAuthorizedUidZeroRegardlessOfInstalledManagerFiles() {
        assertEquals("none",DeviceGuard.rootTypeFromSuProbe(0,"uid=2000(shell)",ksuPresent=true))
        assertEquals("none",DeviceGuard.rootTypeFromSuProbe(1,"uid=0(root)",ksuPresent=true))
        assertEquals("ksu",DeviceGuard.rootTypeFromSuProbe(0,"uid=0(root)",ksuPresent=true))
        assertEquals("magisk",DeviceGuard.rootTypeFromSuProbe(0,"uid=0(root)",ksuPresent=false))
    }

    @Test fun candidateListIncludesCommonKernelSuAndMagiskLocations() {
        assertEquals(listOf("su", "/system/bin/su", "/data/adb/ksu/bin/su", "/data/adb/ap/bin/su", "/system/xbin/su", "/sbin/su", "/debug_ramdisk/su"), DeviceGuard.suCandidates)
    }
}
