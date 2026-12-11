package com.rvc.app.ui.design

/**
 * Platform-neutral design tokens for the v1.0 UI foundation.
 *
 * Values are expressed in dp-like units and alpha fractions rather than
 * Compose types so the contract can be checked by JVM tests without Android.
 * Existing screens do not consume these tokens in this foundation branch.
 */
object WhaleTokens {
    object Spacing {
        const val xs: Float = 4f
        const val sm: Float = 8f
        const val md: Float = 12f
        const val lg: Float = 16f
        const val xl: Float = 24f
    }

    object CornerRadius {
        const val xs: Float = 8f
        const val sm: Float = 12f
        const val md: Float = 16f
        const val lg: Float = 24f
        const val pill: Float = 999f
    }

    object LightOutline {
        /** Outer dark stroke: 8% opacity. */
        const val outerDarkAlpha: Float = 0.08f
        /** Inner white highlight: 85% opacity. */
        const val innerHighlightAlpha: Float = 0.85f
    }

    enum class WindowLevel { Compact, Medium, Expanded }

    /** Material 3-style width breakpoints, kept as a stable pure-Kotlin contract. */
    fun windowLevel(widthDp: Int): WindowLevel = when {
        widthDp < 600 -> WindowLevel.Compact
        widthDp < 840 -> WindowLevel.Medium
        else -> WindowLevel.Expanded
    }
}
