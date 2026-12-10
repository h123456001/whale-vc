package com.rvc.app

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/** Brand-specific settings guidance and guarded navigation for background keep-alive. */
object RomAdaptationHelper {
    enum class Family(val displayName: String) {
        XIAOMI("小米 / Redmi · HyperOS / MIUI"),
        OPPO("OPPO / OnePlus / realme · ColorOS"),
        VIVO("vivo / iQOO · OriginOS"),
        HONOR("荣耀 · MagicOS"),
        HUAWEI("华为 · EMUI / HarmonyOS"),
        SAMSUNG("Samsung · One UI"),
        AOSP("Android 原生 / 其他品牌"),
    }

    data class Candidate(val packageName: String, val className: String)
    data class Guide(val family: Family, val steps: List<String>, val candidates: List<Candidate>)

    fun classify(manufacturer: String?, brand: String?): Family {
        val tokens = listOfNotNull(manufacturer, brand).map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        fun has(vararg names: String) = tokens.any { token -> names.any { token.contains(it) } }
        return when {
            has("xiaomi", "redmi", "poco") -> Family.XIAOMI
            has("oppo", "oneplus", "realme") -> Family.OPPO
            has("vivo", "iqoo") -> Family.VIVO
            has("honor") -> Family.HONOR
            has("huawei") -> Family.HUAWEI
            has("samsung") -> Family.SAMSUNG
            else -> Family.AOSP
        }
    }

    fun guide(manufacturer: String?, brand: String?): Guide {
        val family = classify(manufacturer, brand)
        val steps = when (family) {
            Family.XIAOMI -> listOf("开启「自启动」，并将鲸变的省电策略设为「无限制」。", "最近任务中下滑鲸变卡片加锁，避免清理后台时被关闭。")
            Family.OPPO -> listOf("在「自启动管理」允许鲸变自启动，并关闭其后台耗电限制。", "允许后台活动；多任务页面锁定鲸变，避免一键清理结束服务。")
            Family.VIVO -> listOf("在「后台管理 / 自启动」允许鲸变后台运行与自启动。", "将鲸变加入锁屏清理白名单，并关闭后台高耗电限制。")
            Family.HONOR -> listOf("在「应用启动管理」关闭自动管理，允许自启动、关联启动和后台活动。", "在电池优化中允许后台运行；最近任务锁定鲸变。")
            Family.HUAWEI -> listOf("在「应用启动管理」关闭自动管理，允许自启动、关联启动和后台活动。", "将鲸变加入受保护应用，并将电池优化设为不允许限制。")
            Family.SAMSUNG -> listOf("在「电池」中将鲸变加入「永不自动休眠」应用。", "允许后台数据与电池后台活动；不要将鲸变加入深度休眠应用。")
            Family.AOSP -> listOf("在应用信息的「电池」中允许后台使用，必要时设为不受限制。", "保持通知权限开启；系统若提供电池优化白名单，可允许鲸变后台运行。")
        }
        return Guide(family, steps, candidates(family))
    }

    fun candidates(family: Family): List<Candidate> = when (family) {
        Family.XIAOMI -> listOf(Candidate("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"))
        Family.OPPO -> listOf(
            Candidate("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
            Candidate("com.oplus.safecenter", "com.oplus.safecenter.startupapp.StartupAppListActivity"),
        )
        Family.VIVO -> listOf(
            Candidate("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"),
            Candidate("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
        )
        Family.HONOR -> listOf(Candidate("com.hihonor.systemmanager", "com.hihonor.systemmanager.optimize.process.ProtectActivity"))
        Family.HUAWEI -> listOf(Candidate("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"))
        Family.SAMSUNG -> listOf(Candidate("com.samsung.android.lool", "com.samsung.android.sm.ui.battery.BatteryActivity"))
        Family.AOSP -> emptyList()
    }

    /** Try only resolvable targets; launch failure never escapes and still reaches app details. */
    fun <T> launchFirstAvailable(candidates: List<T>, fallback: T, resolves: (T) -> Boolean, launch: (T) -> Boolean): Boolean {
        for (target in candidates + fallback) {
            if (!runCatching { resolves(target) }.getOrDefault(false)) continue
            if (runCatching { launch(target) }.getOrDefault(false)) return true
        }
        return false
    }

    fun open(context: Context, manufacturer: String? = android.os.Build.MANUFACTURER, brand: String? = android.os.Build.BRAND): Boolean {
        val pm = context.packageManager
        val intents = candidates(classify(manufacturer, brand)).map { candidate ->
            Intent(Intent.ACTION_MAIN)
                .setComponent(ComponentName(candidate.packageName, candidate.className))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return launchFirstAvailable(intents, fallback,
            resolves = { pm.resolveActivity(it, 0) != null },
            launch = { context.startActivity(it); true },
        )
    }
}
