package com.rvc.app

import com.rvc.app.inject.InjectMode

/** Pure decision policy for one-tap voice startup; injection failure never controls local audio startup. */
object OneTapVoiceInjectionPolicy {
    enum class Action { NONE, START_SHIZUKU, START_ROOT, SWITCH_TO_ROOT, LOCAL_ONLY }

    fun decide(mode: InjectMode, shizukuReady: Boolean, rootAvailable: Boolean): Action = when (mode) {
        InjectMode.NORMAL -> Action.NONE
        InjectMode.SHIZUKU -> when {
            shizukuReady -> Action.START_SHIZUKU
            rootAvailable -> Action.SWITCH_TO_ROOT
            else -> Action.LOCAL_ONLY
        }
        InjectMode.ROOT -> if (rootAvailable) Action.START_ROOT else Action.LOCAL_ONLY
        InjectMode.PRIV_APP, InjectMode.SHM -> Action.LOCAL_ONLY
    }
}

/** Earback is the inverse of the legacy local-playback mute flag. */
object EarbackPolicy {
    const val PREFERENCE_KEY = "earback_enabled"
    const val DEFAULT_ENABLED = true

    fun storedEnabledOrDefault(stored: Boolean?): Boolean = stored ?: DEFAULT_ENABLED
    fun muteLocalPlayback(earbackEnabled: Boolean): Boolean = !earbackEnabled
    fun earbackEnabled(muteLocalPlayback: Boolean): Boolean = !muteLocalPlayback
}
