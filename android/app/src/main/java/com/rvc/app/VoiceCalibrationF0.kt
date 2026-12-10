/*
 * Copyright (C) 2026 WhaleVC contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.rvc.app

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import com.rvc.app.nativeengine.Fcpe
import com.rvc.app.nativeengine.FcpeMel
import com.rvc.app.nativeengine.NativeFeatureInput
import com.rvc.app.nativeengine.NativeMel
import com.rvc.app.nativeengine.Rmvpe
import com.rvc.app.nativeengine.takeCopiedFloats
import java.io.File

/** Offline calibration F0 extraction using the app's installed RMVPE/FCPE front-end and model. */
object VoiceCalibrationF0 {
    enum class Backend { RMVPE, FCPE, AUTOCORR }
    data class Estimate(val backend:Backend,val frames:FloatArray)
    fun estimate(filesDir:File,pcm16k:FloatArray,preferred:String="auto"):Estimate {
        val models=com.rvc.app.nativeengine.NativeModelStore()
        val fcpe=models.resolveFcpe(filesDir)
        val rmvpe=models.resolveRmvpe(filesDir)
        if(preferred.equals("fcpe",true)&&fcpe!=null) return runCatching { Estimate(Backend.FCPE,runFcpe(fcpe,pcm16k)) }.getOrElse { Estimate(Backend.AUTOCORR,VoiceAutoCalibrator.estimateF0Frames(pcm16k)) }
        if(preferred.equals("rmvpe",true)&&rmvpe!=null) return runCatching { Estimate(Backend.RMVPE,runRmvpe(rmvpe,pcm16k)) }.getOrElse { Estimate(Backend.AUTOCORR,VoiceAutoCalibrator.estimateF0Frames(pcm16k)) }
        return when {
            fcpe!=null -> runCatching { Estimate(Backend.FCPE,runFcpe(fcpe,pcm16k)) }.getOrElse { if(rmvpe!=null) runCatching { Estimate(Backend.RMVPE,runRmvpe(rmvpe,pcm16k)) }.getOrElse { Estimate(Backend.AUTOCORR,VoiceAutoCalibrator.estimateF0Frames(pcm16k)) } else Estimate(Backend.AUTOCORR,VoiceAutoCalibrator.estimateF0Frames(pcm16k)) }
            rmvpe!=null -> runCatching { Estimate(Backend.RMVPE,runRmvpe(rmvpe,pcm16k)) }.getOrElse { Estimate(Backend.AUTOCORR,VoiceAutoCalibrator.estimateF0Frames(pcm16k)) }
            else -> Estimate(Backend.AUTOCORR,VoiceAutoCalibrator.estimateF0Frames(pcm16k))
        }
    }
    private fun runFcpe(model:File,pcm:FloatArray):FloatArray {
        val mel=FcpeMel.logMel(pcm);val frames=FcpeMel.frames(pcm.size)
        val env=OrtEnvironment.getEnvironment();val session=env.createSession(model.absolutePath,OrtSession.SessionOptions())
        try { OnnxTensor.createTensor(env,NativeFeatureInput.fill(mel),longArrayOf(1,frames.toLong(),FcpeMel.N_MELS.toLong())).use { input->
            session.run(mapOf(session.inputNames.first() to input)).use { result->
                val output=result[0] as OnnxTensor;val shape=(output.info as ai.onnxruntime.TensorInfo).shape;val t=shape[1].toInt();val d=shape[2].toInt();val flat=output.floatBuffer.takeCopiedFloats()
                require(d==Fcpe.N_CLASS) { "FCPE 训练特征必须为 360 维" }
                return Fcpe.decode(flat,t)
            }
        }} finally {session.close()}
    }
    private fun runRmvpe(model:File,pcm:FloatArray):FloatArray {
        val mel=NativeMel.logMel(pcm);val frames=mel.firstOrNull()?.size?:0;val (flat,total)=Rmvpe.padMel(mel);val env=OrtEnvironment.getEnvironment();val session=env.createSession(model.absolutePath,OrtSession.SessionOptions())
        try { OnnxTensor.createTensor(env,NativeFeatureInput.fill(flat),longArrayOf(1,mel.size.toLong(),total.toLong())).use { input->
            session.run(mapOf(session.inputNames.first() to input)).use { result->
                val output=result[0] as OnnxTensor;val d=(output.info as ai.onnxruntime.TensorInfo).shape[2].toInt();return Rmvpe.decode(output.floatBuffer.takeCopiedFloats(),frames,d)
            }
        }} finally {session.close()}
    }
}
