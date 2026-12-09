package com.rvc.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast

/**
 * Legacy HAL socket bridge. Its streaming backend depended on the removed Python
 * runtime and has not yet been migrated to the native stream-qdq engine.
 */
object HalRvcBridge {
    private const val TAG = "RvcHalBridge"

    @Volatile private var running = false

    fun isActive(): Boolean = running

    @Synchronized
    fun start(context: Context, key: Int, rms: Float, idx: Float, prot: Float, roleDir: String? = null) {
        running = false
        val message = "HAL 桥接暂不可用：旧 Python 流式后端已移除，原生 HAL 桥接尚未迁移。App 内原生试听仍可使用。"
        Log.w(TAG, message)
        val appContext = context.applicationContext
        Handler(Looper.getMainLooper()).post {
            runCatching { Toast.makeText(appContext, message, Toast.LENGTH_LONG).show() }
        }
    }

    @Synchronized
    fun stop() {
        running = false
    }
}
