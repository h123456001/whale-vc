/*
 * Copyright (C) 2026 WhaleVC contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.rvc.app.island

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import com.rvc.app.GlassPalette

/**
 * WindowManager bridge. All LayoutParams x/y values are screen-pixel left/top offsets under
 * TOP|START gravity. The collapsed anchor is persisted separately and never overwritten while
 * the expanded full-width panel is displayed.
 */
internal class FloatingIslandHost(private val context: Context) {
    private val wm = context.getSystemService(WindowManager::class.java)
    private var owner: IslandLifecycleHost? = null
    private var view: ComposeView? = null
    private var params: WindowManager.LayoutParams? = null
    private var collapsedAnchor = CutoutAnchorCalculator.AnchorPx(0, 0)
    private var anchorWasPersisted = false
    private var userMovedSinceShow = false
    private var downX = 0
    private var downY = 0
    private var originX = 0
    private var originY = 0
    private var wasDragged = false
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun show(): Boolean {
        if (view != null) return true
        if (!Settings.canDrawOverlays(context)) return false
        val width = displayWidthPx()
        val savedX = readCollapsedX()
        val savedY = readCollapsedY()
        anchorWasPersisted = savedX != null && savedY != null
        collapsedAnchor = if (anchorWasPersisted) {
            CutoutAnchorCalculator.clampCollapsedAnchor(savedX!!, savedY!!, width, displayHeightPx(), estimatedPillWidthPx(), estimatedPillHeightPx())
        } else initialAnchor(estimatedPillWidthPx())

        val currentOwner = IslandLifecycleHost().apply { create() }
        owner = currentOwner
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = collapsedAnchor.x
            y = collapsedAnchor.y
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        val compose = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(currentOwner)
            setViewTreeSavedStateRegistryOwner(currentOwner)
            setViewTreeViewModelStoreOwner(currentOwner)
            setContent {
                val expanded = IslandStateBus.snapshot.collectAsState().value.expanded
                if (expanded) IslandConsole() else IslandCollapsedCapsule()
            }
            addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                if (!anchorWasPersisted && !userMovedSinceShow && !IslandStateBus.snapshot.value.expanded && v.width > 0 && v.rootWindowInsets != null) {
                    collapsedAnchor = initialAnchor(v.width)
                    lp.x = collapsedAnchor.x
                    lp.y = collapsedAnchor.y
                    runCatching { wm.updateViewLayout(v, lp) }
                    anchorWasPersisted = true
                }
            }
            setOnTouchListener { _, event ->
                if (IslandStateBus.snapshot.value.expanded) return@setOnTouchListener false
                when (event.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> {
                        downX = event.rawX.toInt(); downY = event.rawY.toInt()
                        originX = lp.x; originY = lp.y; wasDragged = false; true
                    }
                    android.view.MotionEvent.ACTION_MOVE -> {
                        val dx = event.rawX.toInt() - downX
                        val dy = event.rawY.toInt() - downY
                        if (kotlin.math.abs(dx) + kotlin.math.abs(dy) > context.resources.displayMetrics.density * 8f) wasDragged = true
                        if (wasDragged) {
                            userMovedSinceShow = true
                            updateCollapsedPosition(originX + dx, originY + dy, persist = false)
                        }
                        true
                    }
                    android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                        if (event.actionMasked == android.view.MotionEvent.ACTION_UP) {
                            finishCollapsedDrag()
                            if (!wasDragged && IslandTriggerPolicy.acceptsTouch(IslandStateBus.snapshot.value.triggerMode)) {
                                IslandStateBus.command(IslandCommand.ToggleExpand)
                            }
                        }
                        true
                    }
                    else -> true
                }
            }
        }
        return try {
            wm.addView(compose, lp)
            view = compose; params = lp
            // The root insets/cutout are only available after attachment. Re-center the initial
            // anchor using the measured pill width, but never override a persisted/user anchor.
            compose.post {
                if (view === compose && !anchorWasPersisted && !userMovedSinceShow && !IslandStateBus.snapshot.value.expanded) {
                    collapsedAnchor = initialAnchor(compose.width.takeIf { it > 0 } ?: estimatedPillWidthPx())
                    lp.x = collapsedAnchor.x; lp.y = collapsedAnchor.y
                    runCatching { wm.updateViewLayout(compose, lp) }
                }
            }
            true
        } catch (_: SecurityException) {
            view = null; params = null
            currentOwner.close(); owner = null
            false
        } catch (_: RuntimeException) {
            view = null; params = null
            currentOwner.close(); owner = null
            false
        }
    }

    /** Resize/reposition without mutating the persisted collapsed anchor. */
    fun relayoutForExpanded(expanded: Boolean): Boolean {
        val v = view ?: return false
        val lp = params ?: return false
        val placement = IslandWindowPolicy.forExpanded(expanded, collapsedAnchor)
        val width = if (placement.width == IslandWindowPolicy.Width.MATCH_PARENT) WindowManager.LayoutParams.MATCH_PARENT else WindowManager.LayoutParams.WRAP_CONTENT
        val height = WindowManager.LayoutParams.WRAP_CONTENT
        if (lp.width == width && lp.height == height && lp.x == placement.x && lp.y == placement.y) return true
        lp.width = width
        lp.height = height
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = placement.x
        lp.y = placement.y
        return runCatching { wm.updateViewLayout(v, lp); true }.getOrElse { false }
    }

    fun updatePosition(x: Int, y: Int) = updateCollapsedPosition(x, y, persist = true)

    private fun updateCollapsedPosition(x: Int, y: Int, persist: Boolean) {
        if (IslandStateBus.snapshot.value.expanded) return
        val lp = params ?: return
        val pillW = view?.width?.takeIf { it > 0 } ?: estimatedPillWidthPx()
        val pillH = view?.height?.takeIf { it > 0 } ?: estimatedPillHeightPx()
        collapsedAnchor = CutoutAnchorCalculator.clampCollapsedAnchor(x, y, displayWidthPx(), displayHeightPx(), pillW, pillH)
        if (IslandStateBus.snapshot.value.expanded) return
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = collapsedAnchor.x; lp.y = collapsedAnchor.y
        view?.let { runCatching { wm.updateViewLayout(it, lp) } }
        if (persist) persistCollapsedAnchor()
    }

    private fun finishCollapsedDrag() {
        val v = view ?: return
        val topMagnetPx = (48f * context.resources.displayMetrics.density).toInt()
        val cutout = displayCutout(v)
        val rects = cutout?.boundingRects.orEmpty().map {
            CutoutAnchorCalculator.RectPx(it.left, it.top, it.right, it.bottom)
        }
        val safeTop = cutout?.safeInsetTop ?: 0
        val pillW = v.width.takeIf { it > 0 } ?: estimatedPillWidthPx()
        collapsedAnchor = CutoutAnchorCalculator.magnetToTopCutout(
            collapsedAnchor, displayWidthPx(), pillW, safeTop, rects, topMagnetPx,
        )
        updateCollapsedPosition(collapsedAnchor.x, collapsedAnchor.y, persist = true)
        anchorWasPersisted = true
    }

    private fun initialAnchor(pillWidthPx: Int): CutoutAnchorCalculator.AnchorPx {
        val cutout = view?.let(::displayCutout)
        val rects = cutout?.boundingRects.orEmpty().map {
            CutoutAnchorCalculator.RectPx(it.left, it.top, it.right, it.bottom)
        }
        return CutoutAnchorCalculator.initialCollapsedAnchor(
            displayWidthPx(), pillWidthPx, cutout?.safeInsetTop ?: 0, rects, fallbackTopPx = 0,
        )
    }

    private fun displayCutout(v: ComposeView): android.view.DisplayCutout? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) v.rootWindowInsets?.displayCutout else null

    private fun displayWidthPx(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        wm.currentWindowMetrics.bounds.width()
    } else context.resources.displayMetrics.widthPixels

    private fun displayHeightPx(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        wm.currentWindowMetrics.bounds.height()
    } else context.resources.displayMetrics.heightPixels

    private fun estimatedPillWidthPx() = (128f * context.resources.displayMetrics.density).toInt()
    private fun estimatedPillHeightPx() = (40f * context.resources.displayMetrics.density).toInt()

    private fun readCollapsedX(): Int? = when {
        prefs.contains(KEY_X) -> prefs.getInt(KEY_X, 0)
        prefs.contains(LEGACY_X) -> (prefs.getFloat(LEGACY_X, 0.5f) * displayWidthPx()).toInt()
        else -> null
    }
    private fun readCollapsedY(): Int? = when {
        prefs.contains(KEY_Y) -> prefs.getInt(KEY_Y, 0)
        prefs.contains(LEGACY_Y) -> (prefs.getFloat(LEGACY_Y, 0.12f) * displayHeightPx()).toInt()
        else -> null
    }
    private fun persistCollapsedAnchor() {
        prefs.edit().putInt(KEY_X, collapsedAnchor.x).putInt(KEY_Y, collapsedAnchor.y)
            .remove(LEGACY_X).remove(LEGACY_Y).apply()
    }

    fun hide() {
        val v = view ?: return
        view = null; params = null
        runCatching { v.disposeComposition() }
        runCatching { wm.removeViewImmediate(v) }
        owner?.close(); owner = null
    }

    companion object {
        private const val PREFS = "island"
        private const val KEY_X = "collapsed_x_px"
        private const val KEY_Y = "collapsed_y_px"
        private const val LEGACY_X = "x"
        private const val LEGACY_Y = "y"
    }
}
