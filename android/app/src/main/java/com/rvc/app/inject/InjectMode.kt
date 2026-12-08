package com.rvc.app.inject

/** M1 injection modes; PRIV_APP and SHM are reserved and intentionally not surfaced. */
enum class InjectMode { SHIZUKU, ROOT, NORMAL, PRIV_APP, SHM }

interface MicInjectSink {
    val sinkName: String
    fun write(pcm: ShortArray, offset: Int = 0, len: Int = pcm.size): Int
    fun isRunning(): Boolean
    fun release(gen: Int)
    fun flushSilence()
}
