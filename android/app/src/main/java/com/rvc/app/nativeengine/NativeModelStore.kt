package com.rvc.app.nativeengine

/*
 * Copyright (C) 2026 WhaleVC Contributors.
 * 本文件为 WhaleVC M3 新写（查找顺序思想源自 MicMask 的 ModelStore：
 *  显式目录优先，其次应用私有共享目录；MicMask 原文为 ModelStore.kt，本包按 WhaleVC 的 filesDir 布局改写）。
 * 资产来源与 SHA 钉死是产品决策（U-M3-01）：本文件只定义“去哪找”，不规定“从哪下载”，
 *  找不到时拒绝启动并报明确错误，不静默降级、不虚构下载地址。
 * 本项目以 GNU General Public License v3.0 发布；本文件同样遵循 GPL-3.0。
 * 完整许可证见仓库根目录 LICENSE。
 */

import java.io.File

/**
 * HuBERT / RMVPE / FCPE 等基础模型文件的查找器。
 *
 * 查找顺序（对每个文件名依次尝试，命中第一个存在且非空的文件）：
 *   1. 显式目录（构造参数 explicitDir，如用户在设置页指定的模型目录）；
 *   2. filesDir/shared/（与 M2 导入链路共用的共享区；M2 的角色包在 filesDir/roles/ 下，不冲突）；
 *   3. filesDir/native-models/（M3 基础模型默认目录）。
 *
 * 文件名口径：
 *   HuBERT/ContentVec：hubert.onnx 优先，其次 contentvec.onnx（两者特征维须与角色一致，见 §1.11）；
 *   RMVPE：rmvpe.onnx；FCPE：fcpe.onnx；v1 feat9 头：hubert-feat9-v1.onnx。
 */
class NativeModelStore(
    /** 显式模型目录（可空；设置页“模型目录”用）。 */
    val explicitDir: File? = null,
) {
    private fun candidates(filesDir: File): List<File> = listOfNotNull(
        explicitDir,
        File(filesDir, "shared"),
        File(filesDir, "native-models"),
    )

    private fun find(filesDir: File, vararg names: String): File? {
        for (dir in candidates(filesDir)) {
            for (name in names) {
                val f = File(dir, name)
                if (f.isFile && f.length() > 0) return f
            }
        }
        return null
    }

    /** HuBERT / ContentVec 特征模型（hubert.onnx 或 contentvec.onnx）。 */
    fun resolveHubert(filesDir: File): File? = find(filesDir, "hubert.onnx", "contentvec.onnx")

    /** RMVPE 音高模型。 */
    fun resolveRmvpe(filesDir: File): File? = find(filesDir, "rmvpe.onnx")

    /** FCPE 音高模型（缺失时 openF0 退回 RMVPE，见 §1.13）。 */
    fun resolveFcpe(filesDir: File): File? = find(filesDir, "fcpe.onnx")

    /** v1 角色用的 feat9 头文件（只读既有文件；派生逻辑不移植，见 §0.8 与 U-M3-08）。 */
    fun resolveHubertV1Head(filesDir: File): File? = find(filesDir, "hubert-feat9-v1.onnx")
}
