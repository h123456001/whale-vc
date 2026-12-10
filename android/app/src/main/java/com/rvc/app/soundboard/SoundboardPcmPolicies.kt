/*
 * Copyright (C) 2026 WhaleVC contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.rvc.app.soundboard

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Pure endian/slice-aware codec routines shared by the MediaCodec adapter and JVM tests. */
internal object SoundboardPcmPolicies {
    fun decodeMono(buffer:ByteBuffer,offset:Int,size:Int,channels:Int,floatPcm:Boolean):FloatArray {
        require(offset>=0&&size>=0&&channels>0&&offset+size<=buffer.limit())
        val bytesPerSample=if(floatPcm)4 else 2
        val frameBytes=channels*bytesPerSample
        val frames=size/frameBytes
        val b=buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        b.position(offset);b.limit(offset+frames*frameBytes)
        val out=FloatArray(frames)
        for(i in 0 until frames){var sum=0f;for(c in 0 until channels)sum+=if(floatPcm)b.getFloat() else b.getShort()/32768f;out[i]=sum/channels}
        return out
    }
}
