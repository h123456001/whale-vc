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
        val entry = Catalog.parse(role(schema = 1))!!.roles.single()
        assertEquals("pth", entry.artifact)
        assertEquals(.75f, entry.recommendedIndexRate, 0f)
        assertTrue(entry.canOneTapDownload)
    }
    @Test fun omittedSchemaDefaultsToLegacyV1() {
        assertEquals(1, Catalog.parse("""{"roles":[{"id":"a"}]}""")!!.schema)
    }
    @Test fun schemaTwoIsAccepted() { assertEquals(2, Catalog.parse(role())!!.schema) }
    @Test fun unknownSchemaRejected() { assertNull(Catalog.parse(role(schema = 99))) }
    @Test fun refF0HzParsed() { assertEquals(210f, Catalog.parse(role(fields = JSONObject().put("refF0Hz", 210)))!!.roles.single().refF0Hz!!, .001f) }
    @Test fun nullRefF0HzAllowed() { assertNull(Catalog.parse(role(fields = JSONObject().put("refF0Hz", JSONObject.NULL)))!!.roles.single().refF0Hz) }
    @Test fun absurdRefF0HzRejected() { assertNull(Catalog.parse(role(fields = JSONObject().put("refF0Hz", 1500)))) }
    @Test fun recommendedPitchParsed() { assertEquals(-4, Catalog.parse(role(fields = JSONObject().put("recommendedPitch", -4)))!!.roles.single().recommendedPitch) }
    @Test fun recommendedPitchClampedToSupportedRange() { assertEquals(24, Catalog.parse(role(fields = JSONObject().put("recommendedPitch", 48)))!!.roles.single().recommendedPitch) }
    @Test fun recommendedIndexRateParsed() { assertEquals(.42f, Catalog.parse(role(fields = JSONObject().put("recommendedIndexRate", .42)))!!.roles.single().recommendedIndexRate, .001f) }
    @Test fun invalidRecommendedIndexRateRejected() { assertNull(Catalog.parse(role(fields = JSONObject().put("recommendedIndexRate", 1.5)))) }
    @Test fun qdqArtifactParsed() { assertEquals("qdq", Catalog.parse(role(fields = JSONObject().put("artifact", "qdq")))!!.roles.single().artifact) }
    @Test fun unsupportedArtifactRejected() { assertNull(Catalog.parse(role(fields = JSONObject().put("artifact", "gguf")))) }
    @Test fun v2UnknownLicenseCannotOneTapDownload() {
        val entry = Catalog.parse(role(fields = JSONObject().put("license", "unknown")))!!.roles.single()
        assertFalse(entry.canOneTapDownload)
    }
    @Test fun v2BlankLicenseCannotOneTapDownload() {
        val entry = Catalog.parse(role(fields = JSONObject().put("license", " ")))!!.roles.single()
        assertFalse(entry.canOneTapDownload)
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
