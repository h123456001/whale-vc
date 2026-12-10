package com.rvc.app.island

/** Platform-independent trigger/permission policy for service integration and JVM tests. */
object IslandTriggerPolicy {
    fun accepts(mode: IslandTriggerMode, source: IslandTriggerSource): Boolean = when (source) {
        IslandTriggerSource.TOUCH -> acceptsTouch(mode)
        IslandTriggerSource.VOLUME_KEY -> acceptsVolumeKey(mode)
    }

    fun acceptsTouch(mode: IslandTriggerMode): Boolean = mode != IslandTriggerMode.VOLUME_KEY_ONLY
    fun acceptsVolumeKey(mode: IslandTriggerMode): Boolean = mode != IslandTriggerMode.TOUCH_ONLY

    /** This host only owns visible touch overlays; volume-only deliberately stays visually absent. */
    fun shouldShowVisibleOverlay(enabled: Boolean, canDrawOverlays: Boolean, mode: IslandTriggerMode, expanded: Boolean = false): Boolean =
        enabled && canDrawOverlays && (mode != IslandTriggerMode.VOLUME_KEY_ONLY || expanded)

    fun permissionGrantAllowsEnable(requested: Boolean, canDrawOverlays: Boolean): Boolean = requested && canDrawOverlays
}
