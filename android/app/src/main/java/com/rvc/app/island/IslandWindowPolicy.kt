package com.rvc.app.island

/** Pure WindowManager positioning contract: all x values are left offsets under TOP|START gravity. */
object IslandWindowPolicy {
    enum class Width { WRAP_CONTENT, MATCH_PARENT }
    data class Placement(val width: Width, val x: Int, val y: Int, val microDot: Boolean = false, val notTouchable: Boolean = false)

    fun forExpanded(expanded: Boolean, collapsedAnchor: CutoutAnchorCalculator.AnchorPx): Placement =
        if (expanded) Placement(Width.MATCH_PARENT, 0, collapsedAnchor.y)
        else Placement(Width.WRAP_CONTENT, collapsedAnchor.x, collapsedAnchor.y)

    fun forMode(expanded: Boolean, mode: IslandTriggerMode, collapsedAnchor: CutoutAnchorCalculator.AnchorPx): Placement =
        if (expanded) Placement(Width.MATCH_PARENT, 0, collapsedAnchor.y)
        else Placement(Width.WRAP_CONTENT, collapsedAnchor.x, collapsedAnchor.y,
            microDot = mode == IslandTriggerMode.VOLUME_KEY_ONLY,
            notTouchable = mode == IslandTriggerMode.VOLUME_KEY_ONLY)

    fun islandFlags(expanded: Boolean, mode: IslandTriggerMode): Int =
        android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            if (!expanded && mode == IslandTriggerMode.VOLUME_KEY_ONLY) android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE else 0
}
