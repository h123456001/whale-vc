package com.rvc.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShellRouteGateTest {
    private class MemoryStore(var v: String? = null) : ShellRouteGate.Store {
        override fun get(): String? = v
        override fun set(v: String?) { this.v = v }
    }

    private fun key(device: String = "fp1", mode: String = "shizuku", versionCode: Int = 253) =
        ShellRouteGate.key(device, mode, versionCode)

    @Test fun initiallyNone() {
        assertEquals(ShellRouteGate.Check.NONE, ShellRouteGate.check(MemoryStore(), key()))
    }

    @Test fun rememberedKeyIsBlockedAndRetained() {
        val store = MemoryStore()
        val k = key()
        ShellRouteGate.remember(store, k)
        assertEquals(ShellRouteGate.Check.BLOCKED, ShellRouteGate.check(store, k))
        assertEquals(k, store.get())
    }

    @Test fun modeChangeCleared() {
        val store = MemoryStore()
        ShellRouteGate.remember(store, key())
        assertEquals(ShellRouteGate.Check.CLEARED, ShellRouteGate.check(store, key(mode = "root")))
        assertEquals(null, store.get())
    }

    @Test fun versionChangeCleared() {
        val store = MemoryStore()
        ShellRouteGate.remember(store, key())
        assertEquals(ShellRouteGate.Check.CLEARED, ShellRouteGate.check(store, key(versionCode = 254)))
        assertEquals(null, store.get())
    }

    @Test fun fingerprintChangeCleared() {
        val store = MemoryStore()
        ShellRouteGate.remember(store, key())
        assertEquals(ShellRouteGate.Check.CLEARED, ShellRouteGate.check(store, key(device = "fp2")))
        assertEquals(null, store.get())
    }

    @Test fun privModeNeverGated() {
        val store = MemoryStore()
        ShellRouteGate.remember(store, key(mode = "priv"))
        assertEquals(ShellRouteGate.Check.CLEARED, ShellRouteGate.check(store, key(mode = "priv")))
        assertEquals(null, store.get())
        assertFalse(ShellRouteGate.gated("priv"))
        assertTrue(ShellRouteGate.gated("shizuku"))
        assertTrue(ShellRouteGate.gated("root"))
    }

    @Test fun routingErrorMatches() {
        assertTrue(ShellRouteGate.isRoutingErr("当前 ROM 的 shell 没有 MODIFY_AUDIO_ROUTING 权限"))
    }

    @Test fun routingErrorDoesNotFalseMatch() {
        listOf("registerAudioPolicy 返回 -1", "注入服务无应答", null, "").forEach {
            assertFalse(ShellRouteGate.isRoutingErr(it))
        }
    }

    @Test fun modeForms() {
        assertEquals("shizuku", ShellRouteGate.mode(false, false, false))
        assertEquals("root", ShellRouteGate.mode(false, true, false))
        assertEquals("priv", ShellRouteGate.mode(true, false, false))
        assertEquals("shizuku+shm", ShellRouteGate.mode(false, false, true))
    }

    @Test fun keySanitizesDelimiter() {
        assertEquals("a_b|shizuku|253", key(device = "a|b"))
    }
}
