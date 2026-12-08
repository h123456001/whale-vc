package com.rvc.app

import android.util.Log
import java.io.File

/** Startup diagnostics. Python-era inference probes are explicitly reported unavailable. */
object AutoProbe {
    private const val TAG = "RVC_PROBE"

    fun maybeRun(filesDir: File, nativeLibDir: String) {
        val flag = File(filesDir, "autorun_probe")
        if (!flag.isFile) return
        flag.delete()
        val out = File(filesDir, "probe_result.txt")
        val lines = listOf(
            "=== WhaleVC native probe ${System.currentTimeMillis()} ===",
            "soc=${RoleManager.effectiveSoc()} abi=${android.os.Build.SUPPORTED_ABIS.joinToString()}",
            "providers=${runCatching { ai.onnxruntime.OrtEnvironment.getAvailableProviders().map { it.name } }.fold({ it.toString() }, { "unavailable: ${it.message}" })}",
            "Bundled QNN shared-library probing is retired; QNN is available only through the consented QnnPack flow.",
            "No model inference was run by this startup probe.",
        )
        lines.forEach { Log.i(TAG, it) }
        runCatching { out.writeText(lines.joinToString("\n", postfix = "\n")) }
    }

    fun runMicSelfTest(ctx: android.content.Context, core: RvcCore): String =
        unavailable("Microphone end-to-end diagnostic; start the native stream-qdq preview to exercise the live path")

    fun runOnnxDiag(core: RvcCore): String =
        unavailable("Python ONNX/QNN context diagnostic; use native engine status and QnnPack status")

    fun runOnnxRoleSelfTest(ctx: android.content.Context, core: RvcCore): String =
        unavailable("Python ONNX role self-test; select a stream-qdq role and start the native preview")

    private fun unavailable(message: String): String {
        val result = "不可用：$message。该诊断尚未迁移到原生引擎；没有执行推理。"
        Log.i(TAG, result)
        return result
    }
}
