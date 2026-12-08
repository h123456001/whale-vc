package com.rvc.app

import org.junit.Assert.*
import org.junit.Test

class CatalogValidateTest {
    private val sha = "a".repeat(64)
    private fun text(roles: String = "[{\"id\":\"x\",\"files\":{\"v\":{\"file\":\"x.zip\",\"sha256\":\"$sha\",\"size\":1}}}]", tail: String = "") = "{\"schema\":2,\"roles\":$roles$tail}"

    @Test fun validCatalogHasNoIssues() { assertTrue(Catalog.validate(text()).isEmpty()) }
    @Test fun htmlIsRejected() { assertEquals(Catalog.CheckIssue.Level.ERROR, Catalog.validate("<html>").first().level) }
    @Test fun lfsPointerIsRejected() { assertTrue(Catalog.validate("version https://git-lfs.github.com/spec/v1").any { it.message.contains("LFS") }) }
    @Test fun malformedJsonIsRejected() { assertTrue(Catalog.validate("{").any { it.level == Catalog.CheckIssue.Level.ERROR }) }
    @Test fun emptyRolesIsError() { assertTrue(Catalog.validate(text("[]")).any { it.message == "清单中没有任何角色" }) }
    @Test fun repeatedIdIsWarning() { assertTrue(Catalog.validate(text("[{\"id\":\"x\"},{\"id\":\"x\"}]")).any { it.level == Catalog.CheckIssue.Level.WARNING }) }
    @Test fun missingDigestAndSizeIsWarning() { assertTrue(Catalog.validate(text("[{\"id\":\"x\",\"files\":{\"a\":{}}}]")).count { it.level == Catalog.CheckIssue.Level.WARNING } >= 2) }
    @Test fun parsesHttpsPartsAndPreservesWholeFileIntegrity() { val parsed = Catalog.parse("{\"schema\":2,\"roles\":[{\"id\":\"x\",\"files\":{\"v\":{\"file\":\"x\",\"sha256\":\"$sha\",\"size\":5,\"parts\":[\"https://example.com/a\"]}}}]}")!!; val f = parsed.roles.single().files.getValue("v"); assertEquals(5, f.size); assertEquals(sha, f.sha256); assertEquals(listOf("https://example.com/a"), f.parts) }
    @Test fun pitchIsTopLevelNotShared() { val c = Catalog.parse("{\"schema\":2,\"shared\":[],\"roles\":[{\"id\":\"x\"}],\"pitch\":[{\"file\":\"p\",\"size\":1,\"sha256\":\"$sha\"}]}")!!; assertEquals(1, c.pitch.size); assertTrue(c.shared.isEmpty()) }
    @Test fun oldCatalogFieldsRemainOptional() { val c = Catalog.parse(text())!!; assertTrue(c.roles.single().desc.isEmpty()); assertEquals(0, c.roles.single().sr); assertTrue(c.roles.single().files.values.single().parts.isEmpty()) }
}
