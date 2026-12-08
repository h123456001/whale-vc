package com.rvc.app

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Offline conversion API retained for the UI contract.
 * The previous implementation depended on the removed Python/Chaquopy inference path;
 * native offline streaming is not implemented yet, so conversion fails explicitly.
 */
object OfflineAudioConverter {
    data class Progress(
        val stage: String,
        val fraction: Float,
        val detail: String = "",
    )

    data class Result(
        val outputFile: File,
        val sourceUri: Uri,
        val sourceName: String,
        val roleName: String,
        val inputDurationSec: Double,
        val outputDurationSec: Double,
        val elapsedMs: Long,
        val truncated: Boolean,
    ) {
        val rtf: Double
            get() = if (inputDurationSec > 0.05) (elapsedMs / 1000.0) / inputDurationSec else 0.0
    }

    fun convert(
        context: Context,
        core: RvcCore,
        sourceUri: Uri,
        roleName: String,
        pitch: Float,
        rmsMix: Float,
        indexRate: Float,
        f0Backend: String,
        blockSec: String,
        cancelFlag: AtomicBoolean,
        onProgress: (Progress) -> Unit,
    ): Result {
        throw UnsupportedOperationException(
            "离线变声暂不可用：旧 Python 推理后端已移除，原生离线流式转换尚未迁移。未生成输出文件。"
        )
    }
}
