/*
 * Copyright (C) 2026 WhaleVC contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.rvc.app.island

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.provider.Settings
import com.rvc.app.RvcAudioService
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/** User-enabled WindowManager overlay controller. Its root view and lifecycle are explicitly released. */
class IslandOverlayService : Service() {
    private var host: FloatingIslandHost? = null
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate)
    override fun onCreate() {
        super.onCreate()
        host = FloatingIslandHost(this)
        scope.launch {
            IslandStateBus.commands.collect { command ->
                when (command) {
                    IslandCommand.ToggleExpand -> IslandStateBus.update { it.copy(expanded = !it.expanded) }
                    is IslandCommand.SetExpanded -> IslandStateBus.update { it.copy(expanded = command.expanded) }
                    is IslandCommand.SetFloating -> if (command.enabled) host?.show() else host?.hide()
                    IslandCommand.ToggleEngine -> if (!IslandStateBus.route(command)) {
                        if (IslandStateBus.snapshot.value.engineRunning) RvcAudioService.stop(this@IslandOverlayService) else RvcAudioService.start(this@IslandOverlayService)
                    }
                    IslandCommand.ToggleBypass -> if (!IslandStateBus.route(command)) {
                        val bypass = !IslandStateBus.snapshot.value.bypass
                        IslandStateBus.update { it.copy(bypass = bypass) }
                        if (bypass) RvcAudioService.stop(this@IslandOverlayService) else RvcAudioService.start(this@IslandOverlayService)
                    }
                    is IslandCommand.SelectVoice -> if (!IslandStateBus.route(command)) IslandStateBus.update { it.copy(voiceName = command.roleId) }
                    is IslandCommand.Move -> host?.updatePosition(command.x, command.y)
                }
            }
        }
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.getBooleanExtra(EXTRA_ENABLED, true) == true && Settings.canDrawOverlays(this)) host?.show() else host?.hide()
        return START_NOT_STICKY
    }
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onDestroy() { scope.cancel(); host?.hide(); host=null; super.onDestroy() }
    companion object {
        const val EXTRA_ENABLED = "enabled"
        fun setEnabled(context: Context, enabled: Boolean) {
            if (!enabled) { context.stopService(Intent(context, IslandOverlayService::class.java)); return }
            runCatching { context.startService(Intent(context, IslandOverlayService::class.java).putExtra(EXTRA_ENABLED,true)) }
        }
    }
}
