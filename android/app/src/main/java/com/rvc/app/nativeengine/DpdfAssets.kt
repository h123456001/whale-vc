package com.rvc.app.nativeengine

import com.rvc.app.SharedDownloader
import com.rvc.app.pthimport.ModelCheck
import java.io.File
import java.security.MessageDigest

/** Optional DPDFNet weights. Never packaged; fetching is explicitly user-initiated. */
object DpdfAssets {
    const val FILE_NAME = "dpdfnet2_48khz_hr.onnx"
    const val SIZE = 10_596_848L
    const val SHA256 = "0b399f8a58dc4d70d8cd97541f5c39869406145193b957d00a03b66070944928"
    const val URL = "https://github.com/k2-fsa/sherpa-onnx/releases/download/speech-enhancement-models/dpdfnet2_48khz_hr.onnx"

    fun target(filesDir: File): File = File(File(filesDir, "models"), FILE_NAME)

    fun isVerified(file: File): Boolean = file.isFile && file.length() == SIZE &&
        runCatching { sha256(file) == SHA256 && ModelCheck.onnxProblem(file) == null }.getOrDefault(false)

    fun download(filesDir: File, onProgress: (Long, Long?) -> Unit = { _, _ -> }): File? {
        val dest = target(filesDir)
        if (isVerified(dest)) return dest
        val dir = dest.parentFile ?: return null
        if (!dir.isDirectory && !dir.mkdirs()) return null
        val source = SharedDownloader.validateHttpsSource("DPDFNet2 48 kHz", URL) ?: return null
        if (!SharedDownloader.download(source, dest, SIZE, SHA256, onProgress)) return null
        return dest.takeIf(::isVerified)
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered(64 * 1024).use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
