package com.example.service

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build

/**
 * 偵測目前使用者正在使用（前景）的 App。
 *
 * 用來實作「在某些 App 開啟時不要顯示懸浮氣泡」。
 *
 * 限制說明（Android 的隱私政策）：
 * - Android 10 (API 29) 起，`getRunningTasks()` 只會回傳**自己的** task，
 *   因此無法得知其他 App 是否在前景。
 * - 要可靠取得前景 App，需要 `PACKAGE_USAGE_STATS`（使用量存取）權限，
 *   由使用者在系統設定中手動授權。
 *
 * 因此本類別採兩段式：
 * 1. 若有使用量存取權限 → 以 [android.app.usage.UsageStatsManager] 取得真正的前景 App。
 * 2. 沒有權限 → 退回 `getRunningTasks()`（僅 Android 9 以下有效，
 *    Android 10+ 只會回傳自己的 task，等於無法判斷其他 App）。
 */
object ForegroundAppDetector {

    /** 目前裝置是否為橫屏。 */
    fun isLandscape(context: Context): Boolean =
        context.resources.configuration.orientation ==
            android.content.res.Configuration.ORIENTATION_LANDSCAPE

    /**
     * 是否已取得「使用量存取」權限（Android 5.0+）。
     */
    fun hasUsageAccess(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) return false
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? android.app.AppOpsManager
            ?: return false
        val mode = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(
                    android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(),
                    context.packageName,
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(),
                    context.packageName,
                )
            }
        }.getOrNull() ?: return false
        return mode == android.app.AppOpsManager.MODE_ALLOWED
    }

    /**
     * 取得目前前景 App 的套件名稱；無法判定時回傳 null。
     */
    fun currentForegroundPackage(context: Context): String? {
        // 優先使用使用量存取權限（最可靠）
        if (hasUsageAccess(context)) {
            usageStatsForeground(context)?.let { return it }
        }
        return legacyRunningTasksForeground(context)
    }

    private fun usageStatsForeground(context: Context): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) return null
        return runCatching {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE)
                as? android.app.usage.UsageStatsManager ?: return null
            val now = System.currentTimeMillis()
            val stats = usm.queryUsageStats(
                android.app.usage.UsageStatsManager.INTERVAL_DAILY,
                now - 60_000L,
                now,
            ) ?: return null
            stats.maxByOrNull { it.lastTimeUsed }?.packageName
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun legacyRunningTasksForeground(context: Context): String? {
        return runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                ?: return null
            val tasks = am.getRunningTasks(1) ?: return null
            tasks.firstOrNull()?.topActivity?.packageName
        }.getOrNull()
    }

    /**
     * 開啟系統的「使用量存取」設定頁。
     *
     * 部分裝置（尤其客製化 ROM）沒有 `ACTION_USAGE_ACCESS_SETTINGS` 頁面，
     * 因此依序嘗試多個候選頁面；全部失敗時回傳 false 讓呼叫端提示使用者。
     *
     * @return 是否成功開啟任一設定頁
     */
    fun openUsageAccessSettings(context: Context): Boolean {
        val candidates = buildList {
            add(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS)
            // 退回本 App 的詳細設定頁（部分 ROM 把使用量存取放在應用程式資訊內）
            add(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            add(android.provider.Settings.ACTION_SETTINGS)
        }
        candidates.forEach { action ->
            val intent = android.content.Intent(action).apply {
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                if (action == android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS) {
                    data = android.net.Uri.parse("package:${context.packageName}")
                }
            }
            val ok = runCatching { context.startActivity(intent) }.isSuccess
            if (ok) return true
        }
        return false
    }

    /**
     * 列出使用者可以挑選的 App（已安裝、有啟動器入口），供設定頁使用。
     */
    fun listSelectableApps(context: Context): List<SelectableApp> {
        val pm = context.packageManager
        // 使用 getInstalledPackages 而非 queryIntentActivities：
        // 前者不受 Android 11+ 套件可見性限制，能列出所有已安裝 App。
        // 再以「是否有啟動器 activity」篩選，過濾掉純背景服務。
        val launcherPackages = runCatching {
            val intent = android.content.Intent(android.content.Intent.ACTION_MAIN).apply {
                addCategory(android.content.Intent.CATEGORY_LAUNCHER)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }
                .mapNotNull { it.activityInfo?.packageName }
                .toSet()
        }.getOrDefault(emptySet())

        // 優先使用啟動器查詢結果；只有查不到時才退回全部已安裝套件，
        // 避免每次都做全量 PackageManager 查詢。
        val installed = if (launcherPackages.isNotEmpty()) {
            launcherPackages.mapNotNull { pkg ->
                runCatching { pm.getPackageInfo(pkg, 0) }.getOrNull()
            }
        } else {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getInstalledPackages(0)
                }
            }.getOrDefault(emptyList())
        }

        return installed
            .asSequence()
            .filter { info ->
                // 只列出有啟動器入口的 App；若查不到啟動器（套件可見性限制），
                // 則退回列出所有非系統 App，避免清單空白。
                info.packageName in launcherPackages ||
                    (launcherPackages.isEmpty() &&
                        info.applicationInfo?.flags?.and(
                            android.content.pm.ApplicationInfo.FLAG_SYSTEM,
                        ) == 0)
            }
            .filter { it.packageName != context.packageName }
            .map { info ->
                val label = runCatching {
                    info.applicationInfo?.loadLabel(pm)?.toString()
                }.getOrNull() ?: info.packageName
                SelectableApp(packageName = info.packageName, label = label)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
            .toList()
    }

    /** 可供使用者挑選的 App。 */
    data class SelectableApp(
        val packageName: String,
        val label: String,
    )
}
