package com.rvc.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class CatalogEmptyRolesCompatibilityTest {
    private val emptyRoles = Catalog.CheckIssue(Catalog.CheckIssue.Level.ERROR, "清单中没有任何角色")
    private fun root(schema: Int = 1, shared: Boolean = true) = JSONObject().put("schema", schema).put("shared", if (shared) JSONArray().put(JSONObject()) else JSONArray())

    @Test fun normalRolesWithoutIssuesNeverEmitEmptyRolesWarning() { assertFalse(Catalog.shouldAllowEmptyRolesOnly(emptyList(), root())) }
    @Test fun onlySchemaOneEmptyRolesWithSharedIsAllowed() { assertTrue(Catalog.shouldAllowEmptyRolesOnly(listOf(emptyRoles), root())) }
    @Test fun schemaTwoEmptyRolesWithSharedCanExposeSharedAssets() {
        assertTrue(Catalog.shouldAllowEmptyRolesOnly(listOf(emptyRoles), root(schema = 2)))
    }
    @Test fun emptyRolesWithoutSharedOrWrongSchemaIsNotAllowed() {
        assertFalse(Catalog.shouldAllowEmptyRolesOnly(listOf(emptyRoles), root(shared = false)))
        assertFalse(Catalog.shouldAllowEmptyRolesOnly(listOf(emptyRoles), root(schema = 99)))
    }
    @Test fun pageLfsOrMalformedCatalogErrorsAreNeverAllowed() {
        val page = Catalog.CheckIssue(Catalog.CheckIssue.Level.ERROR, "清单不是 JSON（收到了网页）")
        assertFalse(Catalog.shouldAllowEmptyRolesOnly(listOf(emptyRoles, page), root()))
        assertFalse(Catalog.shouldAllowEmptyRolesOnly(listOf(page), root()))
        assertFalse(Catalog.shouldAllowEmptyRolesOnly(listOf(Catalog.CheckIssue(Catalog.CheckIssue.Level.ERROR, "清单 JSON 非法")), root()))
    }
}
