package com.hephaestus.app.data

import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

class InstalledApp(
    val packageName: String,
    val label: String,
    /** Came with the phone, so it can't be uninstalled. */
    val isSystem: Boolean,
    val bytes: Long,
    /** Null when the phone has no record of it being used. */
    val lastUsed: Long?,
)

enum class AppSort(val label: String) { SIZE("Largest"), UNUSED("Least used"), NAME("Name") }

fun List<InstalledApp>.sortedFor(sort: AppSort): List<InstalledApp> = when (sort) {
    AppSort.SIZE -> sortedByDescending { it.bytes }
    // Never used first, then longest ago; biggest first among equals.
    AppSort.UNUSED -> sortedWith(compareBy<InstalledApp> { it.lastUsed ?: 0L }.thenByDescending { it.bytes })
    AppSort.NAME -> sortedBy { it.label.lowercase() }
}

/** [hasUsageAccess] false means sizes only cover the installers and last use is unknown. */
class AppList(val apps: List<InstalledApp>, val hasUsageAccess: Boolean) {
    val userApps: List<InstalledApp> get() = apps.filterNot { it.isSystem }

    /** Android 7 has no way to read another app's data size. */
    val hasFullSizes: Boolean get() = hasUsageAccess && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
}

object InstalledApps {
    /** Android keeps usage records for about this long. */
    private val USAGE_WINDOW_MS = TimeUnit.DAYS.toMillis(730)

    suspend fun load(context: Context): AppList = withContext(Dispatchers.IO) {
        val packages = context.packageManager
        val access = hasUsageAccess(context)
        val lastUsed = if (access) lastUsed(context) else emptyMap()
        val apps = packages.getInstalledApplications(0).map { info ->
            ensureActive()
            InstalledApp(
                packageName = info.packageName,
                label = info.loadLabel(packages).toString(),
                isSystem = info.flags and ApplicationInfo.FLAG_SYSTEM != 0,
                bytes = (if (access) fullSize(context, info) else null) ?: installerSize(info),
                lastUsed = lastUsed[info.packageName],
            )
        }
        AppList(apps, access)
    }

    @Suppress("DEPRECATION")
    fun hasUsageAccess(context: Context): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java)
        val mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        return if (mode == AppOpsManager.MODE_DEFAULT) {
            context.checkCallingOrSelfPermission(android.Manifest.permission.PACKAGE_USAGE_STATS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            mode == AppOpsManager.MODE_ALLOWED
        }
    }

    /** Some phones only have the general list, not a page for one app. */
    fun usageAccessIntents(context: Context): List<Intent> = listOf(
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${context.packageName}")),
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
    )

    /** Android asks the user to confirm before anything is removed. */
    fun uninstallIntent(app: InstalledApp): Intent =
        Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}"))

    /** The app, its data and its cache, as shown in Android's own settings. */
    @SuppressLint("MissingPermission")
    private fun fullSize(context: Context, info: ApplicationInfo): Long? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        return runCatching {
            val stats = context.getSystemService(StorageStatsManager::class.java)
                .queryStatsForPackage(info.storageUuid, info.packageName, Process.myUserHandle())
            // The data figure already includes the cache.
            stats.appBytes + stats.dataBytes
        }.getOrNull()
    }

    private fun installerSize(info: ApplicationInfo): Long =
        (listOfNotNull(info.sourceDir) + info.splitSourceDirs.orEmpty()).sumOf { File(it).length() }

    private fun lastUsed(context: Context): Map<String, Long> {
        val now = System.currentTimeMillis()
        val start = now - USAGE_WINDOW_MS
        return runCatching {
            context.getSystemService(UsageStatsManager::class.java)
                .queryAndAggregateUsageStats(start, now)
                .mapValues { it.value.lastTimeUsed }
                // Apps that were never opened report a time near 1970.
                .filterValues { it > start }
        }.getOrDefault(emptyMap())
    }
}
