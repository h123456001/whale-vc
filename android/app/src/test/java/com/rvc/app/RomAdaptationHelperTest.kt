package com.rvc.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RomAdaptationHelperTest {
    @Test fun xiaomiRecognizedFromManufacturerCaseInsensitively() = assertEquals(RomAdaptationHelper.Family.XIAOMI, RomAdaptationHelper.classify("XIAOMI", "Mi"))
    @Test fun redmiRecognizedFromBrand() = assertEquals(RomAdaptationHelper.Family.XIAOMI, RomAdaptationHelper.classify("unknown", "Redmi"))
    @Test fun pocoUsesXiaomiPolicy() = assertEquals(RomAdaptationHelper.Family.XIAOMI, RomAdaptationHelper.classify("POCO", "Poco F"))
    @Test fun oppoRecognized() = assertEquals(RomAdaptationHelper.Family.OPPO, RomAdaptationHelper.classify("oppo", "OPPO"))
    @Test fun oneplusUsesColorOsPolicy() = assertEquals(RomAdaptationHelper.Family.OPPO, RomAdaptationHelper.classify("OnePlus", "OnePlus"))
    @Test fun realmeUsesColorOsPolicy() = assertEquals(RomAdaptationHelper.Family.OPPO, RomAdaptationHelper.classify("realme", "RMX"))
    @Test fun vivoRecognized() = assertEquals(RomAdaptationHelper.Family.VIVO, RomAdaptationHelper.classify("vivo", "vivo"))
    @Test fun iqooUsesVivoPolicy() = assertEquals(RomAdaptationHelper.Family.VIVO, RomAdaptationHelper.classify("iQOO", "iQOO"))
    @Test fun honorRecognized() = assertEquals(RomAdaptationHelper.Family.HONOR, RomAdaptationHelper.classify("HONOR", "Magic"))
    @Test fun huaweiRecognized() = assertEquals(RomAdaptationHelper.Family.HUAWEI, RomAdaptationHelper.classify("Huawei", "HUAWEI"))
    @Test fun samsungRecognized() = assertEquals(RomAdaptationHelper.Family.SAMSUNG, RomAdaptationHelper.classify("samsung", "SM-S928B"))
    @Test fun unknownAndBlankUseAospPolicy() = assertEquals(RomAdaptationHelper.Family.AOSP, RomAdaptationHelper.classify("", null))

    @Test fun allGuidesHaveExactlyTwoActionableSteps() {
        RomAdaptationHelper.Family.values().forEach { family ->
            val guide = RomAdaptationHelper.guide(family.name, family.name)
            assertEquals(family, guide.family)
            assertEquals(2, guide.steps.size)
            assertTrue(guide.steps.all { it.length > 12 })
        }
    }

    @Test fun aospDoesNotInventVendorActivity() = assertTrue(RomAdaptationHelper.candidates(RomAdaptationHelper.Family.AOSP).isEmpty())
    @Test fun xiaomiCandidateTargetsSystemSecurityCenter() {
        val candidates = RomAdaptationHelper.candidates(RomAdaptationHelper.Family.XIAOMI)
        assertEquals(1, candidates.size)
        assertEquals("com.miui.securitycenter", candidates.single().packageName)
        assertTrue(candidates.single().className.contains("AutoStart"))
    }
    @Test fun colorOsHasFallbackCandidateForOplusRenaming() {
        val candidates = RomAdaptationHelper.candidates(RomAdaptationHelper.Family.OPPO)
        assertEquals(2, candidates.size)
        assertEquals("com.coloros.safecenter", candidates[0].packageName)
        assertEquals("com.oplus.safecenter", candidates[1].packageName)
    }
    @Test fun vivoCandidatesCoverIqooAndVivoPermissionApps() {
        val candidates = RomAdaptationHelper.candidates(RomAdaptationHelper.Family.VIVO)
        assertEquals(2, candidates.size)
        assertTrue(candidates.any { it.packageName == "com.iqoo.secure" })
        assertTrue(candidates.any { it.packageName == "com.vivo.permissionmanager" })
    }
    @Test fun everyNonAospFamilyHasAtLeastOneVendorCandidate() {
        RomAdaptationHelper.Family.values().filterNot { it == RomAdaptationHelper.Family.AOSP }.forEach {
            assertFalse("missing OEM target for $it", RomAdaptationHelper.candidates(it).isEmpty())
        }
    }
    @Test fun launchSkipsUnresolvableTargetBeforeTryingNext() {
        val launched = mutableListOf<String>()
        val ok = RomAdaptationHelper.launchFirstAvailable(listOf("missing", "vendor"), "details", { it != "missing" }, { launched += it; true })
        assertTrue(ok)
        assertEquals(listOf("vendor"), launched)
    }
    @Test fun launchFailureFallsBackToApplicationDetails() {
        val launched = mutableListOf<String>()
        val ok = RomAdaptationHelper.launchFirstAvailable(listOf("vendor"), "details", { true }, { target ->
            launched += target
            if (target == "vendor") error("activity vanished")
            true
        })
        assertTrue(ok)
        assertEquals(listOf("vendor", "details"), launched)
    }
    @Test fun unresolvedVendorStillUsesResolvableDetailsFallback() {
        val launched = mutableListOf<String>()
        val ok = RomAdaptationHelper.launchFirstAvailable(listOf("vendor"), "details", { it == "details" }, { launched += it; true })
        assertTrue(ok)
        assertEquals(listOf("details"), launched)
    }
    @Test fun allTargetsUnresolvedReturnsFalseWithoutLaunching() {
        var launches = 0
        val ok = RomAdaptationHelper.launchFirstAvailable(listOf("vendor"), "details", { false }, { launches++; true })
        assertFalse(ok)
        assertEquals(0, launches)
    }
    @Test fun eachFamilyProvidesBrandSpecificHumanInstructions() {
        val texts = RomAdaptationHelper.Family.values().map { RomAdaptationHelper.guide(it.name, it.name).steps.joinToString() }
        assertEquals(texts.size, texts.toSet().size)
        assertTrue(texts.all { it.contains("鲸变") })
    }
}
