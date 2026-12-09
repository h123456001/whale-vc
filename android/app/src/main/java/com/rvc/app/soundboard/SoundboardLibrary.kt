/*
 * Copyright (C) 2026 WhaleVC contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.rvc.app.soundboard

import android.content.Context
import android.net.Uri

/** Four private clips, 32 MiB cap; decoder/import happens off the audio thread. */
class SoundboardLibrary(private val context: Context, val mixer: SoundboardMixer=SoundboardMixer()) {
    private val clips=arrayOfNulls<SoundboardDecoder.DecodedClip>(SoundboardDecoder.MAX_SLOTS)
    @Synchronized fun import(slot:Int,uri:Uri):Long {
        require(slot in clips.indices)
        val clip=SoundboardDecoder.decode(context,uri)
        val incoming=clip.pcm48kMono.size.toLong()*4
        val retained=clips.indices.filter { it!=slot }.sumOf { clips[it]?.pcm48kMono?.size?.toLong()?.times(4)?:0L }
        require(incoming+retained<=SoundboardDecoder.MAX_TOTAL_BYTES){"音效库总量超过32MiB"}
        clips[slot]=clip;mixer.install(slot,clip.pcm48kMono)
        return incoming
    }
    fun loadedSlots():Int { var n=0; for(c in clips)if(c!=null)n++;return n }
    fun durationSeconds(slot:Int):Float=clips.getOrNull(slot)?.durationSeconds?:0f
    fun play(slot:Int,mode:SoundboardMode=SoundboardMode.OVERLAY,loop:Boolean=false){mixer.play(slot,mode,loop)}
    fun stopAll(){mixer.stopAll()}
}
