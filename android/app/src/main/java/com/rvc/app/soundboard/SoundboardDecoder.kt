/*
 * Copyright (C) 2026 WhaleVC contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */
package com.rvc.app.soundboard

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.nio.ByteOrder
import kotlin.math.ceil
import kotlin.math.floor

/** Native MediaExtractor/MediaCodec decoder. Invoke from Dispatchers.IO, never from playback. */
object SoundboardDecoder {
    const val TARGET_RATE = 48_000
    const val MAX_SECONDS = 60
    const val MAX_SLOTS = 4
    const val MAX_TOTAL_BYTES = 32 * 1024 * 1024

    data class DecodedClip(val pcm48kMono: FloatArray, val sourceRate: Int, val durationSeconds: Float)

    fun decode(context: Context, uri: Uri): DecodedClip {
        val extractor = MediaExtractor()
        val afd = context.contentResolver.openAssetFileDescriptor(uri, "r") ?: error("无法打开音频文件")
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: error("文件中没有音频轨道")
            extractor.selectTrack(track)
            val sourceFormat = extractor.getTrackFormat(track)
            val mime = sourceFormat.getString(MediaFormat.KEY_MIME) ?: error("音频 MIME 缺失")
            val sourceRate = sourceFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(1)
            val sourceChannels = sourceFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
            val durationUs = if (sourceFormat.containsKey(MediaFormat.KEY_DURATION)) sourceFormat.getLong(MediaFormat.KEY_DURATION) else 0L
            require(durationUs <= MAX_SECONDS * 1_000_000L) { "单条音效不得超过 $MAX_SECONDS 秒" }
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(sourceFormat, null, null, 0)
            codec.start()
            val pcm = ByteArrayOutputStream()
            val info = MediaCodec.BufferInfo()
            var sentEos = false
            var sawOutputEos = false
            var eosRetries = 0
            var outputRate = sourceRate
            var outputChannels = sourceChannels
            var encoding = AudioFormat.ENCODING_PCM_16BIT
            var totalFrames = 0L
            while (!sawOutputEos) {
                if (!sentEos) {
                    val inputIndex = codec.dequeueInputBuffer(10_000L)
                    if (inputIndex >= 0) {
                        val input = codec.getInputBuffer(inputIndex) ?: error("MediaCodec input buffer 缺失")
                        input.clear()
                        val size = extractor.readSampleData(input, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            sentEos = true
                        } else {
                            codec.queueInputBuffer(inputIndex, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outputIndex = codec.dequeueOutputBuffer(info, 10_000L)
                when {
                    outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val fmt = codec.outputFormat
                        if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) outputRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) outputChannels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
                        if (fmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) encoding = fmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        require(encoding == AudioFormat.ENCODING_PCM_16BIT || encoding == AudioFormat.ENCODING_PCM_FLOAT) { "不支持的 PCM 格式" }
                    }
                    outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (sentEos && ++eosRetries > 20) sawOutputEos = true
                    }
                    outputIndex >= 0 -> {
                        eosRetries = 0
                        val output = codec.getOutputBuffer(outputIndex)
                        if (output != null && info.size > 0) {
                            val bytes = output.duplicate().order(ByteOrder.LITTLE_ENDIAN)
                            bytes.position(info.offset)
                            bytes.limit(info.offset + info.size)
                            val frameBytes = outputChannels * if (encoding == AudioFormat.ENCODING_PCM_FLOAT) 4 else 2
                            val frameCount = info.size / frameBytes
                            totalFrames += frameCount
                            require(totalFrames <= MAX_SECONDS.toLong() * outputRate) { "解码音效超过 $MAX_SECONDS 秒上限" }
                            val dst = ByteArray(info.size)
                            bytes.get(dst)
                            pcm.write(dst)
                        }
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) sawOutputEos = true
                        codec.releaseOutputBuffer(outputIndex, false)
                    }
                }
            }
            val bytes = pcm.toByteArray()
            val frames=bytes.size / (outputChannels * if (encoding == AudioFormat.ENCODING_PCM_FLOAT) 4 else 2)
            val mono=SoundboardPcmPolicies.decodeMono(java.nio.ByteBuffer.wrap(bytes),0,bytes.size,outputChannels,encoding==AudioFormat.ENCODING_PCM_FLOAT)
            val result = resampleLinear(mono, outputRate, TARGET_RATE)
            return DecodedClip(result, outputRate, if (outputRate > 0) frames.toFloat() / outputRate else 0f)
        } finally {
            runCatching { codec?.stop() }; runCatching { codec?.release() }
            runCatching { extractor.release() }; runCatching { afd.close() }
        }
    }

    fun resampleLinear(pcm: FloatArray, sourceRate: Int, targetRate: Int): FloatArray {
        if (pcm.size < 2) return pcm
        require(sourceRate > 0 && targetRate > 0)
        if (sourceRate == targetRate) return pcm.copyOf()
        val outCount = ceil(pcm.size.toDouble() * targetRate / sourceRate).toInt().coerceAtLeast(1)
        val out = FloatArray(outCount)
        val step = sourceRate.toDouble() / targetRate
        for (i in out.indices) {
            val pos = i * step
            val lo = floor(pos).toInt().coerceIn(0, pcm.lastIndex)
            val hi = (lo + 1).coerceAtMost(pcm.lastIndex)
            val f = (pos - lo).toFloat()
            out[i] = pcm[lo] + (pcm[hi] - pcm[lo]) * f
        }
        return out
    }
}
