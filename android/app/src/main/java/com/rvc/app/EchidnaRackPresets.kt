/*
 * Copyright (C) 2026 WhaleVC contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.rvc.app

import kotlin.math.pow

/** Validated broadcast-ready Echidna presets. Estimated aggregate linear gain is capped at 2x. */
object EchidnaRackPresets {
    enum class Id { BYPASS, GAME_NOISE, ANCHOR, SWEET_FEMALE, KARAOKE, NIGHT }
    data class Preset(val id:Id,val title:String,val params:EchidnaRack.Params,val maxLinearGain:Float)
    val all:List<Preset> = listOf(
        Preset(Id.BYPASS,"直通",EchidnaRack.Params(highpassOn=false),1.00f),
        Preset(Id.GAME_NOISE,"游戏抗噪",EchidnaRack.Params(gateOn=true,gateThresholdDb=-42f,gateReleaseMs=180f,eqOn=true,eqGains=listOf(-3f,0f,1f,1f,0f),compOn=true,compThresholdDb=-28f,compRatio=2.2f,compMakeupDb=1f),1.58f),
        Preset(Id.ANCHOR,"播音磁性",EchidnaRack.Params(eqOn=true,eqGains=listOf(2f,1f,-1f,1f,1f),compOn=true,compThresholdDb=-22f,compRatio=3f,compMakeupDb=1f),2.00f),
        Preset(Id.SWEET_FEMALE,"清甜女声",EchidnaRack.Params(eqOn=true,eqGains=listOf(-1f,0f,1f,1.5f,1.5f),compOn=true,compRatio=2.5f,compMakeupDb=1f),1.78f),
        Preset(Id.KARAOKE,"K 歌空间感",EchidnaRack.Params(eqOn=true,eqGains=listOf(1f,0f,-1f,1f,1f),compOn=true,compRatio=2f,compMakeupDb=2f),2.00f),
        Preset(Id.NIGHT,"深夜轻声",EchidnaRack.Params(gateOn=true,gateThresholdDb=-55f,gateReleaseMs=250f,compOn=true,compThresholdDb=-34f,compRatio=4f,compMakeupDb=3f),2.00f),
    )
    fun validate(preset:Preset):Boolean {
        val q=preset.params
        val positiveEqDb=if(q.eqOn) q.eqGains.sumOf{it.coerceAtLeast(0f).toDouble()}.toFloat() else 0f
        val maxEq=(positiveEqDb).coerceAtLeast(0f)
        val maxEqLinear = 10f.pow(maxEq/20f)
        val compressorLinear = if(q.compOn) 10f.pow((q.compMakeupDb.coerceAtLeast(0f))/20f) else 1f
        val estimated=maxEqLinear*compressorLinear
        return q.eqGains.size==5 && q.eqGains.all{it.isFinite()&&it in -12f..12f} &&
            q.compMakeupDb.isFinite() && estimated<=minOf(2f,preset.maxLinearGain) && preset.maxLinearGain<=2f &&
            q.gateThresholdDb.isFinite() && q.compRatio.isFinite() && q.compRatio>=1f
    }
    fun safeParams(preset:Preset):EchidnaRack.Params = if(validate(preset)) preset.params else EchidnaRack.Params()
}
