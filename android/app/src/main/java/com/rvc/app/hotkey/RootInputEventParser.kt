/* Copyright (C) 2026 WhaleVC contributors; SPDX-License-Identifier: GPL-3.0-only */
package com.rvc.app.hotkey

import java.io.InputStream

/** Pure Linux 64-bit little-endian input_event decoder/filter. No non-volume codes escape this API. */
object RootInputEventParser {
    const val EVENT_BYTES = 24
    const val EV_KEY = 1
    const val KEY_VOLUMEDOWN = 114
    const val KEY_VOLUMEUP = 115
    const val VALUE_UP = 0
    const val VALUE_DOWN = 1
    const val VALUE_REPEAT = 2

    data class KeyEvent(val seconds: Long, val micros: Long, val code: Int, val value: Int)
    data class VolumeEvent(val event: KeyEvent, val eventTimestampMillis: Long)
    data class ParseResult(val consumedBytes: Int, val event: VolumeEvent?)

    /** Keep the kernel timeval intact; RootInputClock converts it to the boot-relative uptime domain. */
    fun parseFrame(frame: ByteArray): ParseResult? {
        if (frame.size != EVENT_BYTES) return null
        val b = java.nio.ByteBuffer.wrap(frame).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        val seconds = b.long
        val micros = b.long
        val type = b.short.toInt() and 0xffff
        val code = b.short.toInt() and 0xffff
        val value = b.int
        if (type != EV_KEY || code !in KEY_VOLUMEDOWN..KEY_VOLUMEUP || value !in VALUE_UP..VALUE_REPEAT) {
            return ParseResult(EVENT_BYTES, null)
        }
        if (micros !in 0..999_999 || seconds < 0L) return ParseResult(EVENT_BYTES, null)
        val mono = try { Math.addExact(Math.multiplyExact(seconds, 1000L), micros / 1000L) }
            catch (_: ArithmeticException) { return ParseResult(EVENT_BYTES, null) }
        if (mono < 0L) return ParseResult(EVENT_BYTES, null)
        return ParseResult(EVENT_BYTES, VolumeEvent(KeyEvent(seconds, micros, code, value), mono))
    }

    /** Read exactly one native 24-byte frame, tolerating short reads; EOF between frames is null. */
    fun readFrame(input: InputStream): ByteArray? {
        val frame = ByteArray(EVENT_BYTES)
        var offset = 0
        while (offset < frame.size) {
            val count = input.read(frame, offset, frame.size - offset)
            if (count < 0) return if (offset == 0) null else null
            if (count == 0) continue
            offset += count
        }
        return frame
    }
}

/** Maps raw evdev timeval into SystemClock.uptimeMillis() domain. */
object RootInputClock {
    fun eventTimeMillis(seconds: Long, micros: Long): Long? {
        if (seconds < 0 || micros !in 0..999_999) return null
        return try { Math.addExact(Math.multiplyExact(seconds, 1000L), micros / 1000L) }
            catch (_: ArithmeticException) { null }
    }

    /**
     * `cat /dev/input/eventN` cannot set EVIOCSCLOCKID. Android kernels may therefore stamp
     * either realtime or monotonic timeval. Compare the event against both sampled clocks, then
     * translate realtime into uptime; reject implausibly stale/future records.
     */
    fun toMonotonicMillis(seconds: Long, micros: Long, wallNowMs: Long, uptimeNowMs: Long): Long? {
        val raw = eventTimeMillis(seconds, micros) ?: return null
        if (wallNowMs < 0L || uptimeNowMs < 0L) return null
        val wallDistance = distance(raw, wallNowMs)
        val uptimeDistance = distance(raw, uptimeNowMs)
        val converted = if (wallDistance < uptimeDistance) raw - (wallNowMs - uptimeNowMs) else raw
        if (converted < 0L || distance(converted, uptimeNowMs) > 60_000L) return null
        return converted
    }

    private fun distance(a: Long, b: Long): Long = if (a >= b) a - b else b - a
}
