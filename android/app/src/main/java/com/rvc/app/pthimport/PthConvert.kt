package com.rvc.app.pthimport

/*
 * Copyright (C) 2026 Taocrypt (MicMask) — 原始实现见 MicMask。
 * 本文件移植自 https://github.com/Taocrypt/MicMask
 * （commit 705e5505a9edf8bf9796493b2a8a914689ae496d，
 *  原文件 app/src/main/kotlin/com/taocrypt/micmask/PthConvert.kt，106 行），
 * 改动：返回 PthImportResult；单次 openPth 复用；干跑校验；onFail 全覆盖；
 * 仅产暂存目录，由 RoleManager.registerImportedRole 写 manifest 并整包发布。
 * 本项目以 GNU General Public License v3.0 发布；本文件同样遵循 GPL-3.0。
 * 完整许可证见仓库根目录 LICENSE。
 */

import ai.onnxruntime.OrtEnvironment
import android.content.Context
import android.net.Uri
import android.os.StatFs
import com.rvc.app.ArchivePathSafety
import com.rvc.app.PthImportProgress
import java.io.File
import java.nio.file.Files

data class PthImportResult(
    val vid: String,
    val sr: Int,
    val version: String,
    val generatorStd: File?,
    val generatorB50: File?,
    val indexBin: File?,
) {
    init { require(generatorStd != null || generatorB50 != null) { "至少要有一个生成器档位" } }
    val primaryGenerator: File get() = generatorStd ?: generatorB50!!
}

object PthConvert {
    fun checkAdmissible(info: PthImport.Info): String? {
        if (info.f0 != 1) return "仅支持 f0 模型（f0=1），该模型 f0=${info.f0}"
        if (info.version !in setOf("v1", "v2")) return "仅支持 RVC v1/v2，该模型 version=${info.version}"
        if (info.sr !in setOf(32000, 40000, 48000)) return "仅支持 32k/40k/48k，该模型 sr=${info.sr}"
        return null
    }

    fun run(
        ctx: Context,
        uri: Uri,
        displayName: String,
        progress: (String, Int) -> Unit,
        onFail: (String) -> Unit,
        preferredTier: String = "std",
        buildBothTiers: Boolean = false,
    ): PthImportResult? {
        require(preferredTier == "std" || preferredTier == "b50") { "preferredTier 必须为 std 或 b50" }
        val appCtx = ctx.applicationContext
        return PthInstall.convertOnce(uri.toString(), displayName) {
            val work = Files.createTempDirectory(appCtx.cacheDir.toPath(), "pthimport-").toFile()
            var staged: File? = null
            var result: PthImportResult? = null
            try {
                result = convert(appCtx, uri, displayName, work, progress, onFail, preferredTier, buildBothTiers) { staged = it }
            } catch (_: ImportFailed) {
                result = null
            } catch (e: Exception) {
                onFail(PthImportErrors.userMessage(e))
                result = null
            } finally {
                if (result == null) runCatching { staged?.deleteRecursively() }
                runCatching { work.deleteRecursively() }
            }
            result
        }
    }

    private fun convert(
        ctx: Context,
        uri: Uri,
        displayName: String,
        work: File,
        progress: (String, Int) -> Unit,
        onFail: (String) -> Unit,
        preferredTier: String,
        buildBothTiers: Boolean,
        onStaged: (File) -> Unit,
    ): PthImportResult? {
        fun fail(reason: String): Nothing {
            onFail(reason)
            throw ImportFailed()
        }
        progress("正在读取 .pth…", 5)
        val inPth = File(work, "in.pth")
        ctx.contentResolver.openInputStream(uri)?.use { input ->
            inPth.outputStream().use { output -> input.copyTo(output, 64 * 1024) }
        } ?: fail("无法读取所选文件")
        if (!hasDiskHeadroom(ctx, inPth.length(), 3)) {
            fail("存储空间不足：导入需要约 ${inPth.length() * 3 / 1024 / 1024} MB 可用空间")
        }
        return PthImport.openPth(inPth).use { pth ->
            val info = PthImport.info(pth)
            checkAdmissible(info)?.let { fail(it) }
            val base = "${info.version}_${info.sr / 1000}k"
            val emb = if (info.version == "v2") 768 else 256
            progress("正在准备转换模板…", 10)
            val kit = PthTemplateKit.extractNeeded(ctx, base, File(work, "kit"))
                ?: fail("模板缺失：$base（请确认 assets/pthkit.zip 完整）")
            val peakTier = if (buildBothTiers) "std" else preferredTier
            PthImport.estimatePeak(inPth, kit.plan(peakTier).readText())?.let { estimate ->
                val budget = Runtime.getRuntime().maxMemory() * 3 / 4
                if (estimate > budget) {
                    fail("模型过大，当前设备内存不足，请在电脑上转换（预估峰值 ${estimate / 1024 / 1024} MB，上限 ${budget / 1024 / 1024} MB）")
                }
            }
            val cal = PthImport.readCal(kit.calBin, emb)
            val vid = cleanVoiceId(displayName)
            val rolesDir = File(ctx.filesDir, "roles").also {
                require(it.mkdirs() || it.isDirectory) { "无法访问音色目录" }
            }
            val staged = File(rolesDir, ".pth-stage-$vid-${System.currentTimeMillis()}")
            require(staged.mkdirs()) { "无法创建导入暂存目录" }
            onStaged(staged)
            val env = OrtEnvironment.getEnvironment()
            val threads = (Runtime.getRuntime().availableProcessors() * 3 / 4).coerceIn(2, 6)
            val outputs = LinkedHashMap<String, File>()
            val tiers = PthTierPolicy.selected(preferredTier, buildBothTiers).map { tier ->
                tier to PthInstall.suffixes[if (tier == "std") 0 else 1]
            }
            for ((tierIndex, tierAndSuffix) in tiers.withIndex()) {
                val (tier, suffix) = tierAndSuffix
                val tierName = if (tier == "std") "标准档" else "省电档"
                val buildLabel = if (buildBothTiers) "正在生成双档音色 (${tierIndex + 1}/2 $tierName)" else "正在生成${tierName}音色"
                progress("$buildLabel：准备中", if (tierIndex == 0) 12 else 58)
                val plan = PthImport.parsePlan(kit.plan(tier).readText())
                val tmp = File(work, "tmp_f32.onnx")
                val out = File(staged, vid + suffix)
                PthImport.build(
                    env, plan, { sink -> PthImport.weightsToSink(pth, plan, sink) },
                    kit.tplF32(tier), kit.tplQdq(tier), cal, emb, tmp, out, threads,
                ) { stage, fraction ->
                    progress("$buildLabel：$stage", if (buildBothTiers) PthImportProgress.tierPercent(tierIndex, fraction) else PthTierPolicy.singleTierPercent(fraction))
                }
                if (!out.isFile || out.length() <= 0) fail("转换产物为空（$tierName），请重试")
                val validationPct = if (!buildBothTiers) 97 else if (tier == "std") 55 else 95
                progress("$buildLabel：干跑校验", validationPct)
                ModelCheck.dryRunQdq(env, out, emb)?.let { problem ->
                    fail("转换产物校验失败（$tierName）：$problem")
                }
                outputs[tier] = out
                if (tier == "std") System.gc()
            }
            progress("正在注册音色…", 97)
            PthImportResult(
                vid = vid,
                sr = info.sr,
                version = info.version,
                generatorStd = outputs["std"],
                generatorB50 = outputs["b50"],
                indexBin = null,
            )
        }
    }

    private fun cleanVoiceId(displayName: String): String {
        var vid = displayName.substringBeforeLast('.')
            .replace(Regex("[^\\p{L}\\p{N}-]+"), "_")
            .trim('_')
            .ifEmpty { "pth" }
        if (vid.toByteArray(Charsets.UTF_8).size > ArchivePathSafety.MAX_MODEL_ID_UTF8_BYTES) {
            val sb = StringBuilder()
            var used = 0
            for (ch in vid) {
                val n = ch.toString().toByteArray(Charsets.UTF_8).size
                if (used + n > ArchivePathSafety.MAX_MODEL_ID_UTF8_BYTES) break
                sb.append(ch)
                used += n
            }
            vid = sb.toString().trim('_', '-').ifEmpty { "pth" }
        }
        return vid
    }

    private fun hasDiskHeadroom(ctx: Context, bytes: Long, times: Int): Boolean {
        val need = bytes * times
        return StatFs(ctx.cacheDir.path).availableBytes > need &&
            StatFs(ctx.filesDir.path).availableBytes > need
    }
}

private class ImportFailed : Exception()
