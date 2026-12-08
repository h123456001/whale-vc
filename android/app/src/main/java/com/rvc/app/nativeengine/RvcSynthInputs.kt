package com.rvc.app.nativeengine

/*
 * Copyright (C) 2026 Taocrypt (MicMask) — 原始实现见 MicMask。
 * 本文件移植自 https://github.com/Taocrypt/MicMask
 * （commit 705e5505a9edf8bf9796493b2a8a914689ae496d，
 *  原文件 app/src/main/kotlin/com/taocrypt/micmask/RvcSynthInputs.kt，26 行，
 *  全文移植，只改包名）。
 * 本项目以 GNU General Public License v3.0 发布；本文件同样遵循 GPL-3.0。
 * 完整许可证见仓库根目录 LICENSE。
 */

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** ORT can borrow direct buffers. Live inference and simultaneous model probes must have separate storage. */
internal class RvcSynthInputs private constructor(features: Int, frames: Int) {
    private fun direct(bytes: Int) = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder())
    val phone = direct(features * Float.SIZE_BYTES).asFloatBuffer()
    val pitch = direct(frames * Long.SIZE_BYTES).asLongBuffer()
    val pitchf = direct(frames * Float.SIZE_BYTES).asFloatBuffer()

    companion object {
        private val local = ThreadLocal<RvcSynthInputs>()

        fun fill(features: FloatArray, coarse: LongArray, f0: FloatArray): RvcSynthInputs {
            require(coarse.isNotEmpty() && f0.size == coarse.size && features.size % coarse.size == 0)
            val b = local.get()?.takeIf { it.phone.capacity() == features.size && it.pitch.capacity() == coarse.size }
                ?: RvcSynthInputs(features.size, coarse.size).also { local.set(it) }
            b.phone.clear(); b.phone.put(features); b.phone.flip()
            b.pitch.clear(); b.pitch.put(coarse); b.pitch.flip()
            b.pitchf.clear(); b.pitchf.put(f0); b.pitchf.flip()
            return b
        }
    }
}
