package com.rvc.app.island

/** Pure WindowManager positioning contract: all x values are left offsets under TOP|START gravity. */
object IslandWindowPolicy {
    enum class Width { WRAP_CONTENT, MATCH_PARENT }
    data class Placement(val width: Width, val x: Int, val y: Int)

    fun forExpanded(expanded: Boolean, collapsedAnchor: CutoutAnchorCalculator.AnchorPx): Placement =
        if (expanded) Placement(Width.MATCH_PARENT, 0, collapsedAnchor.y)
        else Placement(Width.WRAP_CONTENT, collapsedAnchor.x, collapsedAnchor.y)
}
