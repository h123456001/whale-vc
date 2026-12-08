package com.rvc.app.nativeengine

/*
 * Copyright (C) 2026 Taocrypt (MicMask) — 原始实现见 MicMask。
 * 本文件移植自 https://github.com/Taocrypt/MicMask
 * （commit 705e5505a9edf8bf9796493b2a8a914689ae496d，
 *  原文件 core/src/main/java/micmask/core/CaptureWindow.java，38 行），
 * 改动清单：输入由 short[]（/32768f 归一化）改为 FloatArray（WhaleVC 侧已是 float 链路，
 *  AppAudioPreview 的 InputSpscRing 交来的就是 float PCM，不再二次归一化）；
 * 其余环形缓冲结构（next 写指针回绕、snapshot 拼出时间顺序窗口）照搬。
 * 本项目以 GNU General Public License v3.0 发布；本文件同样遵循 GPL-3.0。
 * 完整许可证见仓库根目录 LICENSE。
 */

/** Recorder-thread history. Each snapshot belongs to one asynchronous inference job. */
internal class NativeCaptureWindow(capacity: Int) {
    init { require(capacity > 0) { "empty capture window" } }
    private val history = FloatArray(capacity)
    private var next = 0

    fun clear() {
        history.fill(0f)
        next = 0
    }

    /** 追加一 hop 的 float PCM（@48k，长度任意；超过容量时回绕覆盖最旧数据）。 */
    fun append(pcm: FloatArray) {
        var offset = 0
        var count = pcm.size
        while (count > 0) {
            val n = minOf(count, history.size - next)
            pcm.copyInto(history, next, offset, offset + n)
            offset += n
            count -= n
            next += n
            if (next == history.size) next = 0
        }
    }

    /** 按时间顺序拼出整窗（长度 == capacity；冷启动时前部为零填充，见 §0.3）。 */
    fun snapshot(): FloatArray {
        val window = FloatArray(history.size)
        val tail = history.size - next
        history.copyInto(window, 0, next, history.size)
        history.copyInto(window, tail, 0, next)
        return window
    }
}
