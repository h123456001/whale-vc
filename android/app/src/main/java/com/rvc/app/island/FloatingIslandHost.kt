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

/** WindowManager bridge; drag deltas are applied as raw screen pixels until release. */
internal class FloatingIslandHost(private val context: Context) {
    private val wm = context.getSystemService(WindowManager::class.java)
    private var owner: IslandLifecycleHost? = null
    private var view: ComposeView? = null
    private var params: WindowManager.LayoutParams? = null
    private var downX = 0
    private var downY = 0
    private var originX = 0
    private var originY = 0
    private var wasDragged = false
    private val prefs = context.getSharedPreferences("island", Context.MODE_PRIVATE)

    fun show() {
        if (view != null || !Settings.canDrawOverlays(context)) return
        val currentOwner = IslandLifecycleHost().apply { create() }
        owner = currentOwner
        val lp = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prefs.getFloat("x", .5f).let { (it * context.resources.displayMetrics.widthPixels).toInt() }
            y = prefs.getFloat("y", .12f).let { (it * context.resources.displayMetrics.heightPixels).toInt() }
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
                if (IslandStateBus.snapshot.value.expanded) {
                    val maxX = (context.resources.displayMetrics.widthPixels - v.width).coerceAtLeast(0)
                    if (lp.x > maxX) updatePosition(maxX, lp.y)
                }
            }
            setOnTouchListener { _, e ->
                if (IslandStateBus.snapshot.value.expanded) return@setOnTouchListener false
                when(e.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> { downX=e.rawX.toInt(); downY=e.rawY.toInt(); originX=lp.x; originY=lp.y; wasDragged=false; true }
                    android.view.MotionEvent.ACTION_MOVE -> {
                        val dx=e.rawX.toInt()-downX; val dy=e.rawY.toInt()-downY
                        if (kotlin.math.abs(dx) + kotlin.math.abs(dy) > context.resources.displayMetrics.density*8f) wasDragged=true
                        updatePosition(originX + dx, originY + dy); true
                    }
                    android.view.MotionEvent.ACTION_UP -> { snapAndPersist(lp); if(!wasDragged) IslandStateBus.command(IslandCommand.ToggleExpand); true }
                    else -> true
                }
            }
        }
        wm.addView(compose, lp)
        view = compose; params=lp
    }
    fun updatePosition(x: Int, y: Int) {
        val lp=params ?: return
        val expanded = IslandStateBus.snapshot.value.expanded
        val minPanelWidthPx = (264f * context.resources.displayMetrics.density).toInt()
        val maxX = (context.resources.displayMetrics.widthPixels - if (expanded) maxOf(minPanelWidthPx, view?.width ?: 0) else (view?.width ?: 0)).coerceAtLeast(0)
        lp.x=x.coerceIn(0,maxX); lp.y=y.coerceAtLeast(0)
        view?.let { runCatching { wm.updateViewLayout(it, lp) } }
    }
    private fun snapAndPersist(lp: WindowManager.LayoutParams) {
        val width=context.resources.displayMetrics.widthPixels
        val height=context.resources.displayMetrics.heightPixels
        val right = (width - (view?.width ?: 0)).coerceAtLeast(0)
        lp.x=if(lp.x < width/2) 0 else right
        lp.y=lp.y.coerceIn(0,height)
        view?.let { runCatching { wm.updateViewLayout(it,lp) } }
        prefs.edit().putFloat("x",lp.x.toFloat()/width.coerceAtLeast(1)).putFloat("y",lp.y.toFloat()/height.coerceAtLeast(1)).apply()
    }
    fun hide() {
        val v=view ?: return
        runCatching { v.disposeComposition(); wm.removeViewImmediate(v) }
        view=null; params=null
        owner?.close(); owner=null
    }
}
