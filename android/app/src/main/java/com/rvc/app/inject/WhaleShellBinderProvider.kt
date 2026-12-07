package com.rvc.app.inject

/*
 * Copyright (C) 2026 Taocrypt (MicMask) — 原始实现见 MicMask。
 * 本文件移植自 https://github.com/Taocrypt/MicMask
 * （commit 705e5505a9edf8bf9796493b2a8a914689ae496d，
 *  原文件 app/src/main/kotlin/com/taocrypt/micmask/inject/ShellBinderProvider.kt），
 * 仅做包名、类名与接收方适配，逻辑未改。
 * 本项目以 GNU General Public License v3.0 发布；本文件同样遵循 GPL-3.0。
 * 完整许可证见仓库根目录 LICENSE。
 */

import android.content.ContentProvider
import android.content.ContentValues
import android.net.Uri
import android.os.Binder
import android.os.Bundle

/** 接收 WhaleShellMain 交回来的注入服务 binder（只认 shell/root 调用）。authority 见 AndroidManifest：${applicationId}.shellbinder */
class WhaleShellBinderProvider : ContentProvider() {
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val uid = Binder.getCallingUid()
        if (uid != 2000 && uid != 0) return null
        if (method != "binder") return null
        val b = extras?.getBinder("binder") ?: return null
        // 拒收（已有活着的注入服务）时回 null：WhaleShellMain 收不到令牌就自行退出，不留孤儿进程
        if (!WhaleShizukuLauncher.onShellBinder(b)) return null
        return Bundle().apply { putBinder("token", WhaleShizukuLauncher.appToken) }
    }
    override fun onCreate() = true
    override fun query(u: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?) = null
    override fun getType(u: Uri): String? = null
    override fun insert(u: Uri, v: ContentValues?): Uri? = null
    override fun delete(u: Uri, s: String?, a: Array<out String>?) = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
}
