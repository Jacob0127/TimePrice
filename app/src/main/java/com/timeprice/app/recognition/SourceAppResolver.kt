package com.timeprice.app.recognition

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import com.timeprice.app.domain.model.SOURCE_UNAVAILABLE

/**
 * Resolves the app that was most recently resumed. Usage is queried only when
 * a confirmed price is about to be written to the opt-in local history.
 *
 * This is foreground-app metadata, not screen content. Without the standard
 * usage-access grant, or when the platform returns no usable event/label, the
 * result is explicitly UNAVAILABLE. We never invent a generic source label.
 */
object SourceAppResolver {
    const val UNAVAILABLE = SOURCE_UNAVAILABLE
    private const val EVENT_LOOKBACK_MS = 10L * 60L * 1000L
    private const val STATS_LOOKBACK_MS = 24L * 60L * 60L * 1000L

    fun hasUsageAccess(context: Context): Boolean = runCatching {
        val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
        @Suppress("DEPRECATION")
        val mode = appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        mode == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    fun resolve(context: Context, now: Long = System.currentTimeMillis()): String {
        if (!hasUsageAccess(context)) return UNAVAILABLE
        return runCatching {
            val packageName = latestForegroundPackage(context, now) ?: return@runCatching UNAVAILABLE
            val label = applicationLabel(context, packageName)
            label.ifBlank { packageName }
        }.getOrDefault(UNAVAILABLE)
    }

    /**
     * Optional supplementary guard for the service. Returns null immediately
     * when usage access is not granted, so own-activity lifecycle tracking is
     * always the permission-free primary mechanism.
     */
    fun foregroundPackageIfAuthorized(context: Context, now: Long = System.currentTimeMillis()): String? {
        if (!hasUsageAccess(context)) return null
        return runCatching { latestForegroundPackage(context, now) }.getOrNull()
    }

    fun isOwnPackageForeground(context: Context, now: Long = System.currentTimeMillis()): Boolean =
        foregroundPackageIfAuthorized(context, now) == context.packageName

    private fun latestForegroundPackage(context: Context, now: Long): String? {
        val manager = context.getSystemService(UsageStatsManager::class.java) ?: return null
        val events = manager.queryEvents(now - EVENT_LOOKBACK_MS, now)
        if (events != null) {
            val event = UsageEvents.Event()
            var newestPackage: String? = null
            var newestTime = Long.MIN_VALUE
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val resumed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    event.eventType == UsageEvents.Event.ACTIVITY_RESUMED
                } else {
                    @Suppress("DEPRECATION")
                    event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
                }
                val packageName = event.packageName
                if (resumed && !packageName.isNullOrBlank() && event.timeStamp >= newestTime) {
                    newestTime = event.timeStamp
                    newestPackage = packageName
                }
            }
            if (newestPackage != null) return newestPackage
        }

        // Some ROM builds return no event stream. Their aggregate table still
        // exposes lastTimeUsed; choose the most recent real resumed package.
        val stats = manager.queryUsageStats(
            UsageStatsManager.INTERVAL_DAILY,
            now - STATS_LOOKBACK_MS,
            now
        ) ?: return null
        return stats.asSequence()
            .filter { it.lastTimeUsed > 0L && it.packageName.isNotBlank() }
            .maxByOrNull { it.lastTimeUsed }
            ?.packageName
    }

    private fun applicationLabel(context: Context, packageName: String): String {
        return try {
            val info: ApplicationInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getApplicationInfo(
                    packageName,
                    PackageManager.ApplicationInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getApplicationInfo(packageName, 0)
            }
            context.packageManager.getApplicationLabel(info).toString().trim()
        } catch (_: PackageManager.NameNotFoundException) {
            packageName
        }
    }
}
