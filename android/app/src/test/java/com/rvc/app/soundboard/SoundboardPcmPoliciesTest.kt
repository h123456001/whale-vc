/* Copyright (C) 2026 WhaleVC contributors; SPDX-License-Identifier: GPL-3.0-only */
package com.rvc.app.soundboard

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

class SoundboardPcmPoliciesTest {
 @Test fun pcm16LittleEndianDecoded(){val b=ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putShort(0x1234).putShort(-32768).apply{flip()};val x=SoundboardPcmPolicies.decodeMono(b,0,4,1,false);assertEquals(0x1234/32768f,x[0],1e-6f);assertEquals(-1f,x[1],1e-6f)}
 @Test fun offsetAndSizeSliceHonored(){val b=ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putShort(111).putShort(222).putShort(333).putShort(444).apply{flip()};val x=SoundboardPcmPolicies.decodeMono(b,4,2,1,false);assertEquals(333/32768f,x[0],1e-6f)}
 @Test fun stereoPcm16AveragesChannels(){val b=ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putShort(16384).putShort(-16384).apply{flip()};assertEquals(0f,SoundboardPcmPolicies.decodeMono(b,0,4,2,false)[0],1e-6f)}
 @Test fun pcmFloatLittleEndianDecoded(){val b=ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putFloat(.25f).putFloat(-.75f).apply{flip()};val x=SoundboardPcmPolicies.decodeMono(b,0,8,1,true);assertEquals(.25f,x[0],0f);assertEquals(-.75f,x[1],0f)}
 @Test fun stereoFloatAveragesChannels(){val b=ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putFloat(.2f).putFloat(.6f).apply{flip()};assertEquals(.4f,SoundboardPcmPolicies.decodeMono(b,0,8,2,true)[0],1e-6f)}
 @Test fun emptySliceReturnsEmpty(){assertEquals(0,SoundboardPcmPolicies.decodeMono(ByteBuffer.allocate(0),0,0,1,false).size)}
 @Test(expected=IllegalArgumentException::class) fun rejectsInvalidSlice(){SoundboardPcmPolicies.decodeMono(ByteBuffer.allocate(2),1,4,1,false)}
 @Test fun resampleSingletonDoesNotCrash(){val x=floatArrayOf(.5f);assertSame(x,SoundboardDecoder.resampleLinear(x,44100,48000))}
 @Test fun resampleIdentityCopiesContent(){assertArrayEquals(floatArrayOf(1f,-1f),SoundboardDecoder.resampleLinear(floatArrayOf(1f,-1f),48000,48000),0f)}
 @Test fun resampleUpsamplingHasExpectedLength(){assertEquals(4,SoundboardDecoder.resampleLinear(floatArrayOf(0f,1f),24000,48000).size)}
 @Test fun resampleDownsampleLengthBounded(){assertEquals(2,SoundboardDecoder.resampleLinear(FloatArray(4){it.toFloat()},96000,48000).size)}
}
