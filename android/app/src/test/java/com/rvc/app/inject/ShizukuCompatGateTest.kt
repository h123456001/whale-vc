package com.rvc.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShizukuCompatGateTest {
    private class MemoryStore(var v: String? = null) : ShellRouteGate.Store {
        override fun get(): String? = v
        override fun set(v: String?) { this.v = v }
    }

    private fun key(
        device: String = "fp1",
        mode: String = "shizuku",
        versionCode: Int = 253,
        managerStamp: String = "stampA",
    ) = ShizukuCompatGate.key(device, mode, versionCode, managerStamp)

    @Test fun initiallyNone() {
        assertEquals(ShizukuCompatGate.Check.NONE, ShizukuCompatGate.check(MemoryStore(), key()))
    }

    @Test fun compatDeathMatchesCaseInsensitively() {
        assertTrue(ShizukuCompatGate.isCompatDeath("ShizukuCompat"))
        assertTrue(ShizukuCompatGate.isCompatDeath("shizukucompat"))
    }

    @Test fun compatDeathMatchesCnfRegex() {
        assertTrue(ShizukuCompatGate.isCompatDeath("ClassNotFoundException: moe.shizuku.api.BinderContainer"))
        assertTrue(ShizukuCompatGate.isCompatDeath("first line\nClassNotFoundException: moe.shizuku.api.BinderContainer\nlast line"))
    }

    @Test fun compatDeathDoesNotFalseMatch() {
        listOf("ClassNotFoundException: com.example.Foo", "shizuku", null, "").forEach {
            assertFalse(ShizukuCompatGate.isCompatDeath(it))
        }
    }

    @Test fun firstCompatDeathRecordsSelf() {
        val store = MemoryStore()
        val k = key()
        assertEquals(ShizukuCompatGate.Check.SELF, ShizukuCompatGate.onCompatDeath(store, k))
        assertEquals("self:$k", store.get())
    }

    @Test fun repeatedDeathInSelfRemainsSelf() {
        val store = MemoryStore()
        val k = key()
        ShizukuCompatGate.onCompatDeath(store, k)
        val prior = store.get()
        assertEquals(ShizukuCompatGate.Check.SELF, ShizukuCompatGate.onCompatDeath(store, k))
        assertEquals(prior, store.get())
    }

    @Test fun selfFailureRecordsBlocked() {
        val store = MemoryStore("self:${key()}")
        val k = key()
        assertTrue(ShizukuCompatGate.onSelfFailed(store, k))
        assertEquals(ShizukuCompatGate.Check.BLOCKED, ShizukuCompatGate.check(store, k))
        assertEquals("block:$k", store.get())
    }

    @Test fun selfFailureOutsideSelfDoesNothing() {
        val store = MemoryStore()
        assertFalse(ShizukuCompatGate.onSelfFailed(store, key()))
        assertNull(store.get())
    }

    @Test fun lateBinderSuccessReturnsBlockedToSelf() {
        val store = MemoryStore("block:${key()}")
        val k = key()
        assertTrue(ShizukuCompatGate.onSelfOk(store, k))
        assertEquals(ShizukuCompatGate.Check.SELF, ShizukuCompatGate.check(store, k))
    }

    @Test fun changedOfficialManagerStampCleared() {
        val store = MemoryStore()
        ShizukuCompatGate.onCompatDeath(store, key(managerStamp = "stampA"))
        assertEquals(
            ShizukuCompatGate.Check.CLEARED,
            ShizukuCompatGate.check(store, key(managerStamp = "stampB")),
        )
        assertNull(store.get())
    }

    @Test fun nonShizukuModeDoesNotRememberGate() {
        val store = MemoryStore()
        val rootKey = key(mode = ShizukuCompatGate.mode(priv = false, root = true))
        assertEquals(ShizukuCompatGate.Check.NONE, ShizukuCompatGate.onCompatDeath(store, rootKey))
        assertNull(store.get())
        assertFalse(ShizukuCompatGate.gated("root"))
        assertTrue(ShizukuCompatGate.gated("shizuku"))
    }

    @Test fun malformedRecordCleared() {
        val store = MemoryStore("garbage")
        assertEquals(ShizukuCompatGate.Check.CLEARED, ShizukuCompatGate.check(store, key()))
        assertNull(store.get())
    }
}
