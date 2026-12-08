package com.rvc.app

import android.content.Context
import android.os.Build
import java.io.File

/** Application services shared by the UI and audio pipeline. */
class RvcCore(applicationContext: Context) {
    private val ctx = applicationContext.applicationContext

    companion object {
        const val DEFAULT_INDEX_RATE = 0.2f
    }

    val prefs = ctx.getSharedPreferences("rvc_prefs", Context.MODE_PRIVATE)
    val appContext: Context get() = ctx
    val filesDir: File get() = ctx.filesDir

    /** Retain the legacy logging call name while routing logs directly to Android. */
    fun logToPy(msg: String) {
        android.util.Log.i("RvcGain", msg)
    }

    fun nativeLibDir(): String = try {
        ctx.applicationInfo.nativeLibraryDir
    } catch (_: Exception) {
        "?"
    }

    /** Resolve the currently selected legacy ONNX model for read-only storage diagnostics. */
    fun onnxModelDir(): File? {
        val id = RoleManager.currentRoleId(prefs)
        if (id != null) {
            val dir = RoleManager.resolveRoleDir(filesDir, id)
            if (dir != null && File(dir, "hutao.onnx").isFile) return dir
        }
        return OrtQnnProbe.findModelDir(filesDir)
    }

    fun needsAllFilesAccess(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        if (android.os.Environment.isExternalStorageManager()) return false
        val dir = onnxModelDir() ?: return true
        val inPrivate = runCatching { dir.canonicalPath.startsWith(filesDir.canonicalPath) }.getOrDefault(false)
        return !inPrivate
    }

    fun storageAccessProblem(): String? {
        if (needsAllFilesAccess()) {
            return "缺少「所有文件访问」权限，无法读取外部模型文件（/sdcard/models）。请点击下方按钮前往授权后重试。"
        }
        val dir = onnxModelDir()
        if (dir != null) {
            val probe = listOf("rmvpe.onnx", "hutao.onnx").map { File(dir, it) }.firstOrNull { it.isFile }
            if (probe != null) {
                val readable = runCatching { probe.inputStream().use { it.read() }; true }.getOrDefault(false)
                if (!readable) return "无法读取模型文件 ${probe.name}（系统拒绝访问 EACCES）。请确认已开启「所有文件访问」权限后重试。"
            }
        }
        val models = File(android.os.Environment.getExternalStorageDirectory(), "models")
        if (models.exists() && !models.canRead()) return "模型目录 /sdcard/models 无法读取，请开启「所有文件访问」权限后重试。"
        return null
    }

    fun allFilesAccessIntent(): android.content.Intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        android.content.Intent(
            android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            android.net.Uri.parse("package:${ctx.packageName}"),
        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    } else {
        android.content.Intent(
            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            android.net.Uri.parse("package:${ctx.packageName}"),
        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun rnNoiseEnabled(): Boolean = prefs.getBoolean("rnnoise_enabled", false)

    /** AudioSource is configurable for diagnostics; defaults to MIC. */
    fun captureAudioSource(): Int = prefs.getInt("capture_audio_source", android.media.MediaRecorder.AudioSource.MIC)
    fun setCaptureAudioSource(src: Int) { prefs.edit().putInt("capture_audio_source", src).apply() }
    fun captureEncoding(): Int = android.media.AudioFormat.ENCODING_PCM_16BIT

    fun rackJsonSafe(): String? {
        if (!prefs.getBoolean("rack_enabled", false)) return null
        val p = EchidnaRack.Params(
            gateOn = prefs.getBoolean("rack_gate_on", false),
            gateThresholdDb = prefs.getFloat("rack_gate_th", -50f),
            eqOn = prefs.getBoolean("rack_eq_on", false) || prefs.getBoolean("rack_hpf_on", true),
            eqGains = listOf(
                prefs.getFloat("rack_eq0", 0f), prefs.getFloat("rack_eq1", 0f),
                prefs.getFloat("rack_eq2", 0f), prefs.getFloat("rack_eq3", 0f),
                prefs.getFloat("rack_eq4", 0f),
            ),
            compOn = prefs.getBoolean("rack_comp_on", false),
            compThresholdDb = prefs.getFloat("rack_comp_th", -24f),
            compRatio = prefs.getFloat("rack_comp_ratio", 3f),
            compMakeupDb = prefs.getFloat("rack_comp_makeup", 3f),
            highpassOn = prefs.getBoolean("rack_hpf_on", true),
            highpassHz = prefs.getFloat("rack_hpf_hz", 80f),
        )
        return p.toJson()
    }

    fun appVersionName(): String = try {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "0.0.0"
    } catch (_: Exception) {
        "0.0.0"
    }

    fun compareVersion(a: String, b: String): Int {
        val pa = a.split(".").map { it.toIntOrNull() ?: 0 }
        val pb = b.split(".").map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return if (x > y) 1 else -1
        }
        return 0
    }

    fun extract(src: String, dst: File) {
        if (!dst.exists()) dst.mkdirs()
        ctx.assets.list(src)?.forEach { name ->
            val full = "$src/$name"
            val child = File(dst, name)
            val isDir = try { ctx.assets.open(full).use { }; false } catch (_: Exception) { true }
            if (isDir) extract(full, child)
            else if (!child.exists()) ctx.assets.open(full).use { ins -> child.outputStream().use { ins.copyTo(it) } }
        }
    }
}
