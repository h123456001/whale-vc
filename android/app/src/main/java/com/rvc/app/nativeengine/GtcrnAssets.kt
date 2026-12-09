package com.rvc.app.nativeengine

import com.rvc.app.SharedDownloader
import com.rvc.app.pthimport.ModelCheck
import java.io.File

/** Optional, user-initiated GTCRN weights; never packaged in the APK. */
object GtcrnAssets {
    const val FILE_NAME = "gtcrn_simple.onnx"
    const val SIZE = 535638L
    const val SHA256 = "e77603ac0c23dac3227dd2d7135b3a585cbee2679048aecfa886657d3ae1b534"
    const val URL = "https://github.com/k2-fsa/sherpa-onnx/releases/download/speech-enhancement-models/gtcrn_simple.onnx"

    fun target(filesDir: File): File = File(File(filesDir, "models"), FILE_NAME)

    fun isVerified(file: File): Boolean = file.isFile && file.length() == SIZE &&
        runCatching { sha256(file) == SHA256 && ModelCheck.onnxProblem(file) == null }.getOrDefault(false)

    fun download(filesDir: File, onProgress: (Long, Long?) -> Unit = { _, _ -> }): File? {
        val dest = target(filesDir)
        if (isVerified(dest)) return dest
        val dir = dest.parentFile ?: return null
        if (!dir.isDirectory && !dir.mkdirs()) return null
        val source = SharedDownloader.validateHttpsSource("GTCRN simple (MIT)", URL) ?: return null
        if (!SharedDownloader.download(source, dest, SIZE, SHA256, onProgress)) return null
        return dest.takeIf(::isVerified)
    }

    private fun sha256(file: File): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered(64 * 1024).use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) { val n=input.read(buffer); if(n<0) break; digest.update(buffer,0,n) }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
