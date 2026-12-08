package com.rvc.app.inject

/*
 * Copyright (C) 2026 Taocrypt (MicMask) — 原始实现见 MicMask。
 * 本文件移植自 https://github.com/Taocrypt/MicMask
 * （commit 705e5505a9edf8bf9796493b2a8a914689ae496d，
 *  原文件 app/src/main/kotlin/com/taocrypt/micmask/inject/InjectorGuard.kt），
 * 裁剪说明：目录与锁名改为按包名动态生成；删除冻结检测（appFrozen/appFrozenWhy）
 * 与崩溃抓取（capturePrevious/markStart/redirectStdio 等），仅保留单例、停止请求、
 * 清理记录与 crashLogCmd；其余逻辑未改。
 * 本项目以 GNU General Public License v3.0 发布；本文件同样遵循 GPL-3.0。
 * 完整许可证见仓库根目录 LICENSE。
 */

import android.os.Process
import java.io.File

/**
 * 注入进程（shell 身份，Shizuku 用户服务或自启 WhaleShellMain）的单例与清理记录。
 *
 * 背景：注入进程不是 App 的进程，vivo「一键清理」/ 强行停止 App 不会结束它。以前只靠
 * 「App 死亡 → System.exit」，一旦退出卡住（或 App 换了一个新的注入进程却没结束旧的），
 * 旧进程会继续持有 AudioPolicy 注入，用户只能重启手机。
 *
 * 双 Flavor 注意：[dirFor] 与 [lockName] 都按包名生成，prod（com.whalevc.app）与
 * design（com.whalevc.design）同时安装时各用各的目录与锁，互不清理对方的注入进程。
 * 调用方必须传真实包名（`BuildConfig.APPLICATION_ID` 或启动参数 `pkg`），不得写死。
 */
object WhaleInjectorGuard {
    /** 注入进程工作目录：/data/local/tmp/<pkg>-inject（shell 可读写，App 经 Shizuku/su 可读写）。 */
    fun dirFor(pkg: String): String = "/data/local/tmp/$pkg-inject"
    /** 清理记录文件。 */
    fun logFor(pkg: String): String = "${dirFor(pkg)}/injector-cleanup.log"
    /** 停止请求：DIR/stop.<pid>（只停这个进程）或 DIR/stop.all（修改时间晚于进程启动 → 停）。 */
    const val STOP_PREFIX = "stop."
    /** 抽象 socket 锁名：<pkg>.injector.lock（方便排查，与停止请求文件互为补充）。 */
    fun lockName(pkg: String): String = "$pkg.injector.lock"

    @Volatile private var lock: android.net.LocalServerSocket? = null
    @Volatile private var lockPkg: String? = null
    @Volatile private var activeProcessGate: ExclusiveProcessGate? = null
    val startWallMs = System.currentTimeMillis()

    private val fmt = java.text.SimpleDateFormat("MM-dd HH:mm:ss.SSS", java.util.Locale.US)

    /** 追加一行清理记录（带时间、本进程 pid）；文件超过 64 KB 时只保留后半。 */
    fun record(pkg: String, line: String) {
        runCatching {
            val f = File(logFor(pkg))
            f.parentFile?.mkdirs()
            if (f.length() > 64 * 1024) runCatching { val t = f.readText(); f.writeText(t.substring(t.length / 2)) }
            f.appendText(synchronized(fmt) { fmt.format(java.util.Date()) } + " [pid ${Process.myPid()} uid ${Process.myUid()}] " + line + "\n")
        }
    }

    /** /proc 里所有名为 <pkg>:injector 的进程（不含自己）。 */
    fun scan(pkg: String): List<Int> {
        val me = Process.myPid()
        val procEntries = File("/proc").list() ?: throw IllegalStateException("cannot enumerate /proc")
        val name = "$pkg:injector"
        val result = ArrayList<Int>()
        for (pid in procEntries.mapNotNull { it.toIntOrNull() }.filter { it != me }) {
            val cmdline = File("/proc/$pid/cmdline")
            if (!cmdline.exists()) continue // a process may exit between proc enumeration and inspection
            val actual = runCatching {
                cmdline.readBytes().takeWhile { it != 0.toByte() }.toByteArray().toString(Charsets.UTF_8)
            }.getOrElse { throw IllegalStateException("cannot inspect process $pid", it) }
            if (actual == name) result += pid
        }
        return result
    }

    /** /proc/<pid>/stat 第 22 列：进程启动时刻（开机后的时钟滴答），比较新旧用；读不到 = -1。 */
    fun startTicks(pid: Int): Long = runCatching {
        val s = File("/proc/$pid/stat").readText()
        s.substring(s.lastIndexOf(')') + 2).split(' ')[19].toLong()
    }.getOrDefault(-1L)

    fun alive(pid: Int) = File("/proc/$pid").exists()

    /**
     * 单例：返回 true = 本进程继续当注入进程；false = 已有更新的注入进程，本进程应退出。
     * [log] 写服务日志（App 连上后经 TX_LOG_DUMP 搬走）。最多耗时约 4 s。
     */
    @Synchronized
    fun acquire(pkg: String, log: (Char, String) -> Unit): Boolean {
        if (lockPkg == pkg && lock != null) return activeProcessGate?.acquire { log('W', it); record(pkg, it) }
            ?: runCatching { scan(pkg).isEmpty() }.getOrDefault(false)
        if (lock != null && lockPkg != pkg) {
            log('E', "单例锁包名不匹配，拒绝复用")
            return false
        }
        var opened: android.net.LocalServerSocket? = null
        val gate = ExclusiveProcessGate(
            openLock = { android.net.LocalServerSocket(lockName(pkg)).also { opened = it } },
            scanPeers = { scan(pkg) },
            nowMs = System::currentTimeMillis,
            sleep = Thread::sleep,
        )
        val acquired = gate.acquire { msg -> log('W', msg); record(pkg, msg) }
        if (acquired) {
            lock = opened
            lockPkg = pkg
            activeProcessGate = gate
        }
        return acquired
    }

    internal fun acquireWith(
        pkg: String,
        openLock: () -> AutoCloseable,
        scanPeers: () -> List<Int>,
        nowMs: () -> Long,
        sleep: (Long) -> Unit,
        log: (String) -> Unit,
        timeoutMs: Long = 4_000L,
    ): Boolean {
        if (lockPkg == pkg && lock != null) return runCatching { scanPeers().isEmpty() }.getOrDefault(false)
        val gate = ExclusiveProcessGate(openLock, scanPeers, nowMs, sleep, timeoutMs)
        return gate.acquire(log)
    }

    /** 看门狗轮询：有针对本进程或全部注入进程的停止请求 → 返回来源说明并删掉请求文件。 */
    fun stopRequested(pkg: String): String? {
        val me = Process.myPid()
        val dir = dirFor(pkg)
        val mine = File(dir, STOP_PREFIX + me)
        if (mine.exists()) {
            val who = runCatching { mine.readText().trim() }.getOrDefault("").ifEmpty { "App" }
            runCatching { mine.delete() }
            return "停止请求（$who）"
        }
        val all = File(dir, STOP_PREFIX + "all")
        if (all.exists() && all.lastModified() >= startWallMs) return "停止全部注入进程的请求"
        return null
    }

    /**
     * 抓某个注入进程相关 logcat 的 shell 命令（注入进程 uid 2000 / App 经 Shizuku、su 都能跑；shell 有 READ_LOGS）。
     * 取 [sinceWallMs] 之后 main/system/crash/events 缓冲，按 pid 或关键词过滤：tombstone（DEBUG / crash_dump）、libc Fatal、
     * AndroidRuntime FATAL、lmkd 查杀、shell 域的 avc denied、Shizuku 用户服务、kill 信号。[pid] ≤ 0 时只按关键词。
     */
    fun crashLogCmd(pkg: String, pid: Int, sinceWallMs: Long, maxLines: Int = 300): String {
        val t = java.text.SimpleDateFormat("MM-dd HH:mm:ss.SSS", java.util.Locale.US).format(java.util.Date(sinceWallMs))
        val byPid = if (pid > 0) "(^|[^0-9.:])$pid([^0-9]|\$)|" else ""
        val re = byPid + "crash_dump|tombstone|DEBUG +:|libc +:.*(Fatal|abort|FORTIFY)|AndroidRuntime|FATAL EXCEPTION|lowmemorykiller|lmkd|killinfo|" +
            "avc: +denied.*u:r:(shell|su|magisk)|ShizukuServer|UserService|${pkg.replace(".", "\\.")}:injector|SIGKILL|SIGSEGV|SIGABRT|SIGBUS"
        return "logcat -d -b main,system,crash,events -v threadtime -T '$t' 2>&1 | grep -E '$re' | tail -n $maxLines"
    }

    /** App 主进程还在不在：/proc/<pid> 存在且进程名就是包名。 */
    fun appAlive(pid: Int, pkg: String): Boolean = runCatching {
        File("/proc/$pid/cmdline").readBytes().takeWhile { it != 0.toByte() }.toByteArray().toString(Charsets.UTF_8) == pkg
    }.getOrDefault(false)
}
