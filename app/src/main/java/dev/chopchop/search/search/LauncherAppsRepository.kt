package dev.chopchop.search.search

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import dev.chopchop.search.diagnostics.DiagnosticsLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.Closeable
import kotlin.coroutines.coroutineContext

/**
 * Android [LauncherApps] source adapter backing [SearchCatalog].
 *
 * Scoped application discovery without requiring QUERY_ALL_PACKAGES permission.
 * Observes package install/uninstall/change lifecycle events via [LauncherApps.Callback]
 * to keep an in-memory [StateFlow] index up to date.
 */
internal class LauncherAppsRepository(
    private val context: Context,
    private val coroutineScope: CoroutineScope = CoroutineScope(Dispatchers.Default + SupervisorJob()),
) : Closeable {
    private val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps

    private val _installedApps = MutableStateFlow<List<AppItem>>(emptyList())
    val installedApps: StateFlow<List<AppItem>> = _installedApps.asStateFlow()

    private val _recentPackageNames = MutableStateFlow<List<String>>(emptyList())
    val recentPackageNames: StateFlow<List<String>> = _recentPackageNames.asStateFlow()

    private var refreshJob: Job? = null
    private val refreshLock = Any()

    private val callback =
        object : LauncherApps.Callback() {
            override fun onPackageAdded(
                packageName: String,
                user: UserHandle,
            ) {
                debouncedRefreshApps()
            }

            override fun onPackageRemoved(
                packageName: String,
                user: UserHandle,
            ) {
                debouncedRefreshApps()
            }

            override fun onPackageChanged(
                packageName: String,
                user: UserHandle,
            ) {
                debouncedRefreshApps()
            }

            override fun onPackagesAvailable(
                packageNames: Array<out String>?,
                user: UserHandle,
                replacing: Boolean,
            ) {
                debouncedRefreshApps()
            }

            override fun onPackagesUnavailable(
                packageNames: Array<out String>?,
                user: UserHandle,
                replacing: Boolean,
            ) {
                debouncedRefreshApps()
            }
        }

    init {
        try {
            launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        } catch (e: Exception) {
            DiagnosticsLogger.warn(TAG, "Failed to register LauncherApps callback: ${e.message}")
        }
    }

    fun refreshApps() {
        triggerRefresh(delayMs = 0L)
    }

    fun refreshRecentApps() {
        coroutineScope.launch(Dispatchers.IO) {
            val recents = queryRecentPackages()
            coroutineContext.ensureActive()
            _recentPackageNames.value = recents
        }
    }

    private fun debouncedRefreshApps(delayMs: Long = 300L) {
        triggerRefresh(delayMs = delayMs)
    }

    private fun triggerRefresh(delayMs: Long) {
        synchronized(refreshLock) {
            refreshJob?.cancel()
            refreshJob =
                coroutineScope.launch(Dispatchers.IO) {
                    if (delayMs > 0L) {
                        delay(delayMs)
                    }
                    val apps = queryInstalledApps()
                    val recents = queryRecentPackages()
                    coroutineContext.ensureActive()
                    _installedApps.value = apps
                    _recentPackageNames.value = recents
                }
        }
    }

    fun launchApp(appItem: AppItem): Boolean =
        try {
            val componentName = ComponentName(appItem.packageName, appItem.className)
            launcherApps.startMainActivity(componentName, Process.myUserHandle(), null, null)
            true
        } catch (_: Exception) {
            fallbackLaunch(appItem.packageName)
        }

    private fun fallbackLaunch(packageName: String): Boolean =
        try {
            val intent =
                context.packageManager.getLaunchIntentForPackage(packageName)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            if (intent != null) {
                context.startActivity(intent)
                true
            } else {
                false
            }
        } catch (e: Exception) {
            DiagnosticsLogger.warn(TAG, "Failed to launch package $packageName: ${e.message}")
            false
        }

    private suspend fun queryInstalledApps(): List<AppItem> =
        try {
            val userHandle = Process.myUserHandle()
            val activityList: List<LauncherActivityInfo> =
                launcherApps.getActivityList(null, userHandle) ?: emptyList()

            activityList
                .filter { it.applicationInfo.packageName != context.packageName }
                .map { info ->
                    coroutineContext.ensureActive()
                    val iconBitmap =
                        runCatching {
                            info.getBadgedIcon(0)?.toBitmap(width = 96, height = 96)?.asImageBitmap()
                        }.getOrNull()

                    AppItem(
                        label = info.label?.toString() ?: info.applicationInfo.packageName,
                        packageName = info.applicationInfo.packageName,
                        className = info.componentName.className,
                        icon = iconBitmap,
                    )
                }.sortedBy { it.label.lowercase() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DiagnosticsLogger.error(TAG, "Failed querying installed apps", e)
            emptyList()
        }

    private fun queryRecentPackages(): List<String> {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return emptyList()
        val mode =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName,
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName,
                )
            }
        if (mode != AppOpsManager.MODE_ALLOWED) return emptyList()

        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val homePackage =
            runCatching {
                context.packageManager
                    .resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
                    ?.activityInfo
                    ?.packageName
            }.getOrNull()

        val usageStatsManager =
            context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return emptyList()
        val now = System.currentTimeMillis()
        val lastResumedMap = LinkedHashMap<String, Long>()

        runCatching {
            val events = usageStatsManager.queryEvents(now - 24 * 3600_000L, now)
            val event = UsageEvents.Event()
            while (events != null && events.hasNextEvent()) {
                events.getNextEvent(event)
                if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                    val pkg = event.packageName
                    if (pkg != null) {
                        lastResumedMap[pkg] = maxOf(lastResumedMap[pkg] ?: 0L, event.timeStamp)
                    }
                }
            }
        }

        if (lastResumedMap.size < 8) {
            runCatching {
                val stats =
                    usageStatsManager.queryUsageStats(
                        UsageStatsManager.INTERVAL_DAILY,
                        now - 7 * 24 * 3600_000L,
                        now,
                    )
                if (stats != null) {
                    for (stat in stats) {
                        if (stat.lastTimeUsed > 0L) {
                            val pkg = stat.packageName
                            if (pkg != null) {
                                lastResumedMap[pkg] = maxOf(lastResumedMap[pkg] ?: 0L, stat.lastTimeUsed)
                            }
                        }
                    }
                }
            }
        }

        return lastResumedMap.entries
            .filter { (pkg, _) ->
                pkg != context.packageName &&
                    pkg != homePackage &&
                    pkg != "com.android.systemui"
            }.sortedByDescending { it.value }
            .take(16)
            .map { it.key }
    }

    /**
     * Unregisters the [LauncherApps.Callback] to prevent memory leaks.
     */
    fun unregister() {
        synchronized(refreshLock) {
            refreshJob?.cancel()
            refreshJob = null
        }
        try {
            launcherApps.unregisterCallback(callback)
        } catch (_: Exception) {
            // Already unregistered or unavailable
        }
    }

    override fun close() = unregister()

    private companion object {
        const val TAG = "LauncherAppsRepo"
    }
}
