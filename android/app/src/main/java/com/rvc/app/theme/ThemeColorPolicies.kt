/*
 * Copyright (C) 2026 WhaleVC contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.rvc.app.theme

import java.io.File
import kotlin.math.max
import kotlin.math.min

/** Pure Kotlin theme utilities suitable for JVM tests. Pixels are ARGB ints. */
object ThemeColorPolicies {
    const val MAX_BLUR_DP = 25f
    const val DEFAULT_OVERLAY = .42f
    fun clampBlur(value: Float) = value.coerceIn(0f, MAX_BLUR_DP)
    fun clampOverlay(value: Float) = value.coerceIn(0f, 1f)
    fun medianCut(pixels: IntArray, maxColors: Int = 5): List<Int> {
        val sampled = pixels.asSequence().filter { (it ushr 24) > 0 }.distinct().toList()
        if (sampled.isEmpty()) return emptyList()
        data class Box(val values: List<Int>) {
            fun range(): Int = (0..2).maxOf { c -> values.maxOf { channel(it,c) } - values.minOf { channel(it,c) } }
        }
        val boxes = mutableListOf(Box(sampled))
        while (boxes.size < maxColors.coerceAtLeast(1)) {
            val idx = boxes.indices.maxByOrNull { boxes[it].range() } ?: break
            val b=boxes.removeAt(idx); if (b.values.size < 2) { boxes.add(b); break }
            val channel=(0..2).maxBy { c -> b.values.maxOf { channel(it,c) } - b.values.minOf { channel(it,c) } }
            val sorted=b.values.sortedBy { channel(it,channel) }; val mid=sorted.size/2
            boxes.add(Box(sorted.subList(0,mid))); boxes.add(Box(sorted.subList(mid,sorted.size)))
        }
        return boxes.map { b ->
            fun avg(c:Int)=b.values.map { channel(it,c) }.average().toInt().coerceIn(0,255)
            (0xFF shl 24) or (avg(0) shl 16) or (avg(1) shl 8) or avg(2)
        }
    }
    fun luminance(argb:Int): Double {
        fun linear(v:Int):Double { val s=v/255.0; return if(s<=.04045) s/12.92 else Math.pow((s+.055)/1.055,2.4) }
        return .2126*linear((argb shr 16) and 255)+.7152*linear((argb shr 8) and 255)+.0722*linear(argb and 255)
    }
    fun contrast(a:Int,b:Int):Double { val x=luminance(a); val y=luminance(b); return (max(x,y)+.05)/(min(x,y)+.05) }
    fun ensureReadable(argb:Int, background:Int, minimum:Double=4.5):Int {
        if(contrast(argb,background)>=minimum) return argb
        val black=0xFF000000.toInt(); val white=0xFFFFFFFF.toInt()
        return if(contrast(black,background)>=contrast(white,background)) black else white
    }
    private fun channel(c:Int,index:Int)=when(index){0->(c shr 16) and 255;1->(c shr 8) and 255;else->c and 255}
}
