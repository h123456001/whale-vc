package com.rvc.app.nativeengine

/*
 * Copyright (C) 2026 Taocrypt (MicMask) — 原始实现见 MicMask。
 * 本文件移植自 https://github.com/Taocrypt/MicMask
 * （commit 705e5505a9edf8bf9796493b2a8a914689ae496d，
 *  原文件 app/src/main/kotlin/com/taocrypt/micmask/QnnVocoder.kt 的 qnnOpts（:301-314），
 *  与 app/src/main/kotlin/com/taocrypt/micmask/QnnHubert.kt 的 knownBad/markBad（:146-148）与
 *  6031/6033 码表（:154-161）的思想），
 * 改动清单：QnnVocoder 的 writeGraph（dec 改写）与 QnnHubert 的 rewrite（dyn8 改写）不移植——
 * M3 的 QNN 路径是整图会话（_stream_qdq.onnx 原样进 QNN EP），不做图手术；
 * qnnOpts 的会话选项按整图口径改写（context_file_path 指向整图上下文缓存）；
 * 失败记忆按“模型 + SoC + QNN 版本 + 架构”记 .json（与 QnnHubert 的 knownBad 同构）；
 * L.* 日志改为 android.util.Log。
 * 本项目以 GNU General Public License v3.0 发布；本文件同样遵循 GPL-3.0。
 * 完整许可证见仓库根目录 LICENSE。
 */

import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.util.Log
import java.io.File

/**
 * QNN EP 整图会话（M3 的 QNN 路径）。
 *
 * 与 MicMask 的区别：MicMask 的 QNN 路径是“拆分后 dec 上 NPU”（QnnVocoder.writeGraph 改写 dec 图）；
 * M3 是“整图上 NPU”（_stream_qdq.onnx 原样进 QNN EP，由 ORT 在端侧生成上下文并缓存）。
 * 首次生成约数秒（MicMask qnntest-4-ort129 历史记录：缓存生成 6.6–9.1 s、加载 173–204 ms），
 * 缓存命中后只加载。生成/加载/运行任一失败 → 记 knownBad → 永久回退 ORT CPU（本进程 + 落盘记忆）。
 *
 * ORT Java 1.22.0 的 QNN EP 入口与 provider option 键名须主体合入时以 libs/onnxruntime-qnn-1.22.0.jar
 * 实际 API 逐行核对（U-M3-02）；若 1.22 的方法名与 1.29 不同，以 jar 实测为准，不得按本文件的推测硬编。
 */
internal object NativeQnn {
    private const val TAG = "WhaleNativeQnn"

    /** QNN EP 会话的上下文（组件目录 + 整图上下文缓存文件 + 失败记忆文件）。 */
    class QnnContext(
        /** QnnPack 下载的组件目录（qnn-2.42.0-<arch>）。 */
        val dir: File,
        /** 整图上下文缓存文件（ORT QNN EP 生成，命名含模型指纹 + 架构 + QNN 版本）。 */
        val ctxFile: File,
        /** 失败记忆文件（knownBad）。 */
        val badFile: File,
        val arch: String,
    )

    /**
     * 准备 QNN 上下文：解析架构 → 找已下载目录 → 生成上下文缓存路径。
     * 未下载 / 非已知骁龙 / 已记 knownBad 时抛 NativeEngineException（调用方回退 ORT）。
     */
    fun prepare(config: NativeEngineConfig): QnnContext {
        val ctx = config.qnnContext
            ?: throw NativeEngineException("QNN 需要应用 Context（NativeEngineConfig.qnnContext 未传）")
        val arch = QnnPack.deviceArch()
            ?: throw NativeEngineException("本机不是已知骁龙机型，QNN 不可用（QnnPack.deviceArch() == null）")
        if (!QnnPack.verified(arch)) {
            Log.w(TAG, "QNN 架构 $arch 未真机验证（仅 V75 验证过），仍尝试建会话，失败即回退（U-M3-03）")
        }
        val dirs = QnnPack.appDirs(ctx, arch, allowInternal = false)
        val dir = QnnPack.installedDir(dirs, arch)
            ?: throw NativeEngineException("QNN 运行库未下载（架构 $arch），请先在设置页下载 QNN 组件")
        val role = StreamQdqRole.open(config.roleDir)
        val genFile = role.generatorFor(config.tier)
        val stem = genFile.nameWithoutExtension
        val ctxFile = File(dir, "$stem.qnn${config.tier.blockMs}_${arch}_2.42.0.ctx.onnx")
        val badFile = File(dir, "$stem.qnn_${arch}_bad.json")
        if (badFile.isFile) {
            val why = runCatching { org.json.JSONObject(badFile.readText()).optString("why") }.getOrDefault("?")
            throw NativeEngineException("本机 QNN 整图已知不可用（之前判定：$why），已回退 CPU")
        }
        return QnnContext(dir, ctxFile, badFile, arch)
    }

    /**
     * 建 QNN EP 整图会话。Java 侧入口为 ORT Java 1.21/1.28 公开 API
     * `OrtSession.SessionOptions.addQnn(Map<String,String>)`（onnxruntime.ai 官方 JavaDoc；
     * 1.22.0 的 jar 仍须主体合入时以 libs/onnxruntime-qnn-1.22.0.jar 实际方法列表逐行核对，U-M3-02）。
     * provider option 键名按 MicMask QnnVocoder.kt:301-314 的 qnnOpts 对齐：
     * backend_path（QnnPack 目录下的 libQnnHtp.so 绝对路径）、htp_performance_mode=burst、
     * enable_htp_fp16_precision=1、ep.context_enable=1、ep.context_file_path=<ctxFile>、
     * ep.context_embed_mode=1。
     *
     * 注意（ORT 上游 issue #31353，2026 年实测，ORT 1.27.0 / SM8750）：QNN HTP 在骁龙 8 Elite 上
     * 建会话不抛错，但 GetCapability() 返回 0 个支持节点，全部静默回退 CPU；htp_arch=79 不在 ORT 枚举内
     * （仅 68/69/73/75/81 有效）。因此本引擎不在建会话成功后即宣称“已上 NPU”：
     * 后端状态以后续真机测速（首块合成耗时与 profiling）为准；1.22.0 在 SM8750 上的行为仍须真机验证（U-M3-03）。
     */
    fun openSession(env: OrtEnvironment, qnn: QnnContext, model: File, mk: () -> OrtSession.SessionOptions): OrtSession {
        val opts = mk()
        return try {
            opts.addQnn(
                mapOf(
                    "backend_path" to File(qnn.dir, "libQnnHtp.so").absolutePath,
                    "htp_performance_mode" to "burst",
                    "enable_htp_fp16_precision" to "1",
                    "ep.context_enable" to "1",
                    "ep.context_file_path" to qnn.ctxFile.absolutePath,
                    "ep.context_embed_mode" to "1",
                )
            )
            NativeOrtLoad.create(env, model) { opts }
        } catch (t: Throwable) {
            runCatching { opts.close() }
            markBad(qnn, t.message ?: t.javaClass.simpleName)
            throw t
        }
    }

    /** 记失败（按模型 + SoC + QNN 版本 + 架构；之后直接跳过，不再反复尝试）。 */
    fun markBad(qnn: QnnContext, why: String) {
        runCatching {
            qnn.badFile.writeText(
                org.json.JSONObject().apply {
                    put("why", why)
                    put("arch", qnn.arch)
                    put("qnn", QnnPack.VERSION)
                    put("time", System.currentTimeMillis())
                }.toString()
            )
        }
        Log.w(TAG, "QNN 整图已记 knownBad（${qnn.badFile.name}）：$why")
    }

    /** 清除失败记忆（设置页“重试 NPU”用）。 */
    fun clearBad(qnn: QnnContext) {
        runCatching { qnn.badFile.delete() }
    }
}
