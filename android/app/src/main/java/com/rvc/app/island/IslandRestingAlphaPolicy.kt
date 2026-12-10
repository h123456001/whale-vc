package com.rvc.app.island

/** Pure idle-alpha contract for the collapsed floating-island capsule. */
object IslandRestingAlphaPolicy {
    const val IDLE_DELAY_MS = 4_000L
    const val FADED_ALPHA = .35f
    fun targetAlpha(expanded: Boolean, microDot: Boolean, idleMs: Long): Float =
        if (!expanded && !microDot && idleMs >= IDLE_DELAY_MS) FADED_ALPHA else 1f
}
