/*
 * Copyright (C) 2026 WhaleVC contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.rvc.app

import android.content.Context
import com.rvc.app.nativeengine.AmbientResidualSync
import com.rvc.app.nativeengine.SileroVadGate
import com.rvc.app.soundboard.BgmSoftLimiter
import com.rvc.app.soundboard.SoundboardMixer
import com.rvc.app.vinyl.LocalTrackStreamer

/** Shared sole-writer bus; only rvc-playback calls mixInPlace before output. */
object AudioMixBus {
    val soundboard = SoundboardMixer()
    val vad = SileroVadGate()
    private var vadAdapter: com.rvc.app.nativeengine.SileroVadOrtAdapter? = null
    val ambient = AmbientResidualSync()
    @Volatile var vinyl: LocalTrackStreamer? = null
    @Volatile var vinylTitle: String = "选择本地伴奏开始播放"
    @Synchronized fun ensureVinyl(appContext: Context): LocalTrackStreamer {
        vinyl?.let { return it }
        return LocalTrackStreamer(appContext.applicationContext).also { vinyl = it }
    }
    @Volatile var lagP50Ms: Long = 0L
    @Volatile var gtcrnEnabled: Boolean = false
    @Volatile private var gtcrnDenoiser: com.rvc.app.nativeengine.GtcrnDenoiser? = null
    @Synchronized fun enableGtcrn(model: java.io.File) {
        if (!com.rvc.app.nativeengine.GtcrnAssets.isVerified(model)) throw IllegalArgumentException("GTCRN 模型未通过 SHA-256 验签")
        if (gtcrnDenoiser == null) gtcrnDenoiser = com.rvc.app.nativeengine.GtcrnDenoiser(model)
        gtcrnEnabled = true
    }
    @Synchronized fun loadGtcrn(model: java.io.File) {
        require(com.rvc.app.nativeengine.GtcrnAssets.isVerified(model)) { "GTCRN 模型未通过 SHA-256 验签" }
        val replacement = com.rvc.app.nativeengine.GtcrnDenoiser(model)
        gtcrnDenoiser?.close()
        gtcrnDenoiser = replacement
    }
    fun processGtcrn(input: FloatArray, output: FloatArray, count: Int): Boolean =
        gtcrnDenoiser?.process48k(input, output, count) == true
    @Synchronized fun disableGtcrn() {
        gtcrnEnabled = false
        gtcrnDenoiser?.close()
        gtcrnDenoiser = null
    }
    @Synchronized fun loadVadModel(file: java.io.File) {
        val adapter=com.rvc.app.nativeengine.SileroVadOrtAdapter(file)
        vad.installPredictor(adapter::probability)
        vadAdapter?.close();vadAdapter=adapter
    }
    fun captureVadInPlace(buffer:FloatArray,length:Int):Boolean=vad.process48kInPlace(buffer,length)
    fun captureRawResidual(raw: FloatArray, rawCount: Int, denoised: FloatArray, denoisedCount: Int) =
        ambient.capturePair(raw, rawCount, denoised, denoisedCount)
    fun mixInPlace(buffer: FloatArray, length: Int, lagP50Ms:Long=this.lagP50Ms) {
        this.lagP50Ms=lagP50Ms
        ambient.mixInPlace(buffer, length, lagP50Ms)
        soundboard.mixInPlace(buffer, length)
        vinyl?.mixInPlace(buffer, length)
        BgmSoftLimiter.limitInPlace(buffer, length)
    }
}
