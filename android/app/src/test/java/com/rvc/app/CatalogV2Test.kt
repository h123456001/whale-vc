package com.rvc.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogV2Test {
    private val sha = "b".repeat(64)
    private fun role(schema: Int = 2, fields: JSONObject = JSONObject()): String {
        val file = JSONObject().put("file", "voice.pth").put("sha256", sha).put("size", 1024)
        val entry = JSONObject().put("id", "voice").put("name", "Voice").put("permission", "authorized")
            .put("files", JSONObject().put("v/1", file))
        val keys = fields.keys()
        while (keys.hasNext()) { val key = keys.next(); entry.put(key, fields.get(key)) }
        return JSONObject().put("schema", schema).put("roles", JSONArray().put(entry)).toString()
    }

    @Test fun schemaOneLegacyEntryRemainsCompatible() {
        val entry = Catalog.parse(role(schema = 1, fields = JSONObject().put("license", "MIT")))!!.roles.single()
        assertEquals("pth", entry.artifact)
        assertEquals(.75f, entry.recommendedIndexRate, 0f)
        assertTrue(entry.canOneTapDownload)
    }
    @Test fun omittedSchemaDefaultsToLegacyV1() {
        assertEquals(1, Catalog.parse("""{"roles":[{"id":"a"}]}""")!!.schema)
    }
    @Test fun nullSchemaDefaultsToLegacyCompatibility() {
        assertEquals(1, Catalog.parse("""{"schema":null,"roles":[{"id":"a"}]}""")!!.schema)
    }
    @Test fun omittedSchemaWithV2FieldsInfersV2ForLicenseSafety() {
        val entry = Catalog.parse("""{"roles":[{"id":"a","artifact":"qdq","license":"unknown"}]}""")!!
        assertEquals(2, entry.schema)
        assertFalse(entry.roles.single().canOneTapDownload)
    }
    @Test fun schemaTwoIsAccepted() { assertEquals(2, Catalog.parse(role())!!.schema) }
    @Test fun unknownSchemaRejected() { assertNull(Catalog.parse(role(schema = 99))) }
    @Test fun schemaAsStringIsRejectedRatherThanDowngradedToV1() {
        assertNull(Catalog.parse("""{"schema":"2","roles":[{"id":"r","license":"unknown"}]}"""))
    }
    @Test fun refF0HzParsed() { assertEquals(210f, Catalog.parse(role(fields = JSONObject().put("refF0Hz", 210)))!!.roles.single().refF0Hz!!, .001f) }
    @Test fun nullRefF0HzAllowed() { assertNull(Catalog.parse(role(fields = JSONObject().put("refF0Hz", JSONObject.NULL)))!!.roles.single().refF0Hz) }
    @Test fun outOfRangeRefF0HzFallsBackToNull() {
        assertNull(Catalog.parse(role(fields = JSONObject().put("refF0Hz", 1200)))!!.roles.single().refF0Hz)
    }
    @Test fun recommendedPitchParsed() { assertEquals(-4, Catalog.parse(role(fields = JSONObject().put("recommendedPitch", -4)))!!.roles.single().recommendedPitch) }
    @Test fun recommendedPitchClampedToSupportedRange() { assertEquals(24, Catalog.parse(role(fields = JSONObject().put("recommendedPitch", 48)))!!.roles.single().recommendedPitch) }
    @Test fun recommendedIndexRateParsed() { assertEquals(.42f, Catalog.parse(role(fields = JSONObject().put("recommendedIndexRate", .42)))!!.roles.single().recommendedIndexRate, .001f) }
    @Test fun invalidRecommendedIndexRateFallsBackToDefault() {
        assertEquals(.75f, Catalog.parse(role(fields = JSONObject().put("recommendedIndexRate", 1.5)))!!.roles.single().recommendedIndexRate, 0f)
    }
    @Test fun qdqArtifactParsed() { assertEquals("qdq", Catalog.parse(role(fields = JSONObject().put("artifact", "qdq")))!!.roles.single().artifact) }
    @Test fun unsupportedArtifactFallsBackToPth() {
        assertEquals("pth", Catalog.parse(role(fields = JSONObject().put("artifact", "gguf")))!!.roles.single().artifact)
    }
    @Test fun v2UnknownLicenseCannotOneTapDownload() {
        val entry = Catalog.parse(role(fields = JSONObject().put("license", "unknown")))!!.roles.single()
        assertFalse(entry.canOneTapDownload)
    }
    @Test fun nullLicenseParsesAsNullNotLiteralString() {
        val parsed = Catalog.parse(role(fields = JSONObject().put("license", JSONObject.NULL)))!!
        assertNull(parsed.roles.single().license)
    }
    @Test fun v2BlankLicenseCannotOneTapDownload() {
        val entry = Catalog.parse(role(fields = JSONObject().put("license", " ")))!!.roles.single()
        assertFalse(entry.canOneTapDownload)
    }
    @Test fun legacyV1UndeclaredLicenseRetainsDownloadCompatibility() {
        val entry = Catalog.parse(role(schema = 1))!!.roles.single()
        assertTrue(entry.canOneTapDownload)
    }
    @Test fun placeholderLicensesCannotBypassDownloadComplianceGate() {
        listOf("TBD", "NOASSERTION", "unknown-license", "unknown (tbd)").forEach { placeholder ->
            val entry = Catalog.parse(role(fields = JSONObject().put("license", placeholder)))!!.roles.single()
            assertFalse("accepted placeholder license $placeholder", entry.canOneTapDownload)
        }
    }
    @Test fun knownLicenseAllowsOneTapDownload() {
        val entry = Catalog.parse(role(fields = JSONObject().put("license", "MIT")))!!.roles.single()
        assertTrue(entry.canOneTapDownload)
    }
    @Test fun licenseUrlOnlyAcceptsHttps() {
        val unsafe = Catalog.parse(role(fields = JSONObject().put("licenseUrl", "http://example.org/license")))!!.roles.single()
        val safe = Catalog.parse(role(fields = JSONObject().put("licenseUrl", "https://example.org/license")))!!.roles.single()
        assertNull(unsafe.licenseUrl)
        assertEquals("https://example.org/license", safe.licenseUrl)
    }
    @Test fun roleMirrorsKeepOnlyHttpsSources() {
        val mirrors = JSONObject().put("github", "https://github.com/example/voice").put("bad", "http://example.org/voice")
        val entry = Catalog.parse(role(fields = JSONObject().put("mirrors", mirrors)))!!.roles.single()
        assertEquals(mapOf("github" to "https://github.com/example/voice"), entry.mirrors)
    }
    @Test fun invalidRoleShaRejected() {
        val raw = JSONObject(role()).getJSONArray("roles").getJSONObject(0)
        raw.getJSONObject("files").getJSONObject("v/1").put("sha256", "ABC")
        assertNull(Catalog.parse(JSONObject(role()).put("roles", JSONArray().put(raw)).toString()))
    }
    @Test fun legacyV1UppercaseShaNormalizesForWireCompatibility() {
        val raw = JSONObject(role(schema = 1)).getJSONArray("roles").getJSONObject(0)
        raw.getJSONObject("files").getJSONObject("v/1").put("sha256", "B".repeat(64))
        val data = Catalog.parse(JSONObject(role(schema = 1)).put("roles", JSONArray().put(raw)).toString())
        assertEquals(sha, data!!.roles.single().files.getValue("v/1").sha256)
    }
    @Test fun uppercaseRoleShaRejectedAsNotCanonicalLowercaseHex() {
        val raw = JSONObject(role()).getJSONArray("roles").getJSONObject(0)
        raw.getJSONObject("files").getJSONObject("v/1").put("sha256", "B".repeat(64))
        assertNull(Catalog.parse(JSONObject(role()).put("roles", JSONArray().put(raw)).toString()))
    }
    @Test fun sharedAndRoleMirrorPolicyRemainsSeparate() {
        val entry = Catalog.parse(role(fields = JSONObject().put("mirrors", JSONObject().put("huggingface", "https://huggingface.co/x"))))!!.roles.single()
        assertTrue(entry.mirrors.containsKey("huggingface"))
        assertNotNull(entry.files["v/1"])
    }
}
