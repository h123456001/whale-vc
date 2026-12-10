/*
 * Copyright (C) 2026 WhaleVC contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.rvc.app

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt

/** 3-second voice calibration from caller-supplied F0 front-end estimates (Hz, 0=unvoiced). */
object VoiceAutoCalibrator {
    data class Plan(val id:String,val title:String,val pitchShift:Int,val indexRate:Float,val protect:Float)
    data class Result(val medianF0:Float,val voicedFrames:Int,val plans:List<Plan>)
    fun calibrateRmvpe(hidden:Array<FloatArray>,targetCenterHz:Float=180f):Result = calibrate(com.rvc.app.nativeengine.Rmvpe.decode(hidden),targetCenterHz)
    fun calibrateFcpe(salience:FloatArray,frames:Int,targetCenterHz:Float=180f):Result = calibrate(com.rvc.app.nativeengine.Fcpe.decode(salience,frames),targetCenterHz)
    fun calibratePcm16k(pcm16k:FloatArray,targetCenterHz:Float=180f):Result = calibrate(estimateF0Frames(pcm16k),targetCenterHz)
    /** 25ms autocorrelation fallback at 10ms frame rate; RMVPE/FCPE frontends may replace this estimate. */
    fun estimateF0Frames(pcm:FloatArray,sampleRate:Int=16_000):FloatArray {
        val frame=sampleRate/40;val hop=sampleRate/100
        if(pcm.size<frame)return FloatArray(0)
        val count=1+(pcm.size-frame)/hop
        return FloatArray(count){frameIndex->
            val start=frameIndex*hop
            var energy=0.0;for(i in 0 until frame){val x=pcm[start+i].toDouble();energy+=x*x}
            if(energy<1e-8) return@FloatArray 0f
            val minLag=(sampleRate/900).coerceAtLeast(2);val maxLag=minOf(sampleRate/50,frame-1)
            var bestLag=0;var best=-1.0
            for(lag in minLag..maxLag){var corr=0.0;var e2=0.0;for(i in 0 until frame-lag){val a=pcm[start+i].toDouble();val b=pcm[start+i+lag].toDouble();corr+=a*b;e2+=b*b};val norm=corr/kotlin.math.sqrt((energy*e2).coerceAtLeast(1e-12));if(norm>best){best=norm;bestLag=lag}}
            if(best<.35||bestLag==0)0f else sampleRate.toFloat()/bestLag
        }
    }
    fun calibrate(f0Hz:FloatArray,targetCenterHz:Float=180f):Result {
        val clean=f0Hz.take(300).asSequence().filter{it.isFinite()&&it in 50f..1000f}.map{foldOctave(it)}.toList()
        if(clean.isEmpty())return Result(0f,0,defaultPlans())
        val median=robustMedian(clean)
        val semitones=(12.0*ln(targetCenterHz.coerceIn(70f,500f)/median)/ln(2.0)).toInt().coerceIn(-12,12)
        val low=clean.count{it<median*.65f || it>median*1.55f}
        val stability=1f-(low.toFloat()/clean.size).coerceIn(0f,1f)
        val idx=(.12f+.18f*stability).coerceIn(0f,.4f)
        val prot=(.25f+.4f*(1f-stability)).coerceIn(.1f,.8f)
        return Result(median,clean.size,listOf(
            Plan("natural","自然贴合",semitones,idx,prot),
            Plan("warm","甜美 / 磁性",(semitones+if(median<170f)2 else -1).coerceIn(-12,12),(idx*.8f).coerceIn(0f,1f),(prot+.08f).coerceAtMost(1f)),
            Plan("match","强特征匹配",(semitones*1.25f).toInt().coerceIn(-12,12),(idx+.12f).coerceAtMost(1f),(prot-.05f).coerceAtLeast(0f)),
        ))
    }
    fun foldOctave(hz:Float):Float {var v=hz;while(v>420f)v/=2f;while(v<70f)v*=2f;return v}
    fun robustMedian(values:List<Float>):Float {
        if(values.isEmpty())return 0f
        val first=values.sorted();val med=first[first.size/2]
        val deviations=values.map{abs(it-med)}.sorted();val mad=deviations[deviations.size/2]
        val limit=(3f*1.4826f*mad).coerceAtLeast(8f)
        val kept=values.filter{abs(it-med)<=limit}.sorted()
        return kept[kept.size/2]
    }
    private fun defaultPlans()=listOf(Plan("natural","自然贴合",0,.2f,.4f),Plan("warm","甜美 / 磁性",1,.16f,.48f),Plan("match","强特征匹配",0,.32f,.35f))
}
