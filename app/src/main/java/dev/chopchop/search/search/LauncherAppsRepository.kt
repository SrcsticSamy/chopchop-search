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
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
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
    private var recentAppsJob: Job? = null
    private val refreshLock = Any()

    @Volatile
    private var hasWarmedInitialIcons = false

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
                AppIconCache.invalidatePackage(packageName)
                debouncedRefreshApps()
            }

            override fun onPackageChanged(
                packageName: String,
                user: UserHandle,
            ) {
                AppIconCache.invalidatePackage(packageName)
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
                packageNames?.forEach { AppIconCache.invalidatePackage(it) }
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
        synchronized(refreshLock) {
            recentAppsJob?.cancel()
            recentAppsJob =
                coroutineScope.launch(Dispatchers.IO) {
                    val recents = queryRecentPackages()
                    coroutineContext.ensureActive()
                    _recentPackageNames.value = recents
                }
        }
    }

    private fun debouncedRefreshApps(delayMs: Long = DEBOUNCE_REFRESH_MS) {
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
                    coroutineContext.ensureActive()
                    _installedApps.value = apps
                    if (!hasWarmedInitialIcons && apps.isNotEmpty()) {
                        hasWarmedInitialIcons = true
                        AppIconCache.warmIcons(context, apps)
                    }
                }
        }
    }

    fun launchApp(
        appItem: AppItem,
        launchOptions: Bundle? = null,
    ): Boolean =
        try {
            val componentName = ComponentName(appItem.packageName, appItem.className)
            launcherApps.startMainActivity(componentName, Process.myUserHandle(), null, launchOptions)
            true
        } catch (_: Exception) {
            fallbackLaunch(appItem.packageName, launchOptions)
        }

    private fun fallbackLaunch(
        packageName: String,
        launchOptions: Bundle? = null,
    ): Boolean =
        try {
            val intent =
                context.packageManager.getLaunchIntentForPackage(packageName)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            if (intent != null) {
                if (launchOptions != null) {
                    context.startActivity(intent, launchOptions)
                } else {
                    context.startActivity(intent)
                }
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
                    AppItem(
                        label = info.label?.toString() ?: info.applicationInfo.packageName,
                        packageName = info.applicationInfo.packageName,
                        className = info.componentName.className,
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
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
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
        var currentForegroundPackage: String? = null

        runCatching {
            val events = usageStatsManager.queryEvents(now - RECENT_WINDOW_MS, now)
            val event = UsageEvents.Event()
            while (events != null && events.hasNextEvent()) {
                events.getNextEvent(event)
                if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                    val pkg = event.packageName
                    if (pkg != null && pkg != context.packageName && pkg != SYSTEM_UI_PACKAGE) {
                        currentForegroundPackage = pkg
                        lastResumedMap[pkg] = maxOf(lastResumedMap[pkg] ?: 0L, event.timeStamp)
                    }
                }
            }
        }

        val excludeCurrent = currentForegroundPackage.takeIf { it != homePackage }

        return lastResumedMap.entries
            .filter { (pkg, _) ->
                pkg != context.packageName &&
                    pkg != homePackage &&
                    pkg != SYSTEM_UI_PACKAGE &&
                    pkg != excludeCurrent
            }.sortedByDescending { it.value }
            .take(MAX_RECENT_PACKAGES)
            .map { it.key }
    }

    /**
     * Unregisters the [LauncherApps.Callback] to prevent memory leaks.
     */
    fun unregister() {
        synchronized(refreshLock) {
            refreshJob?.cancel()
            refreshJob = null
            recentAppsJob?.cancel()
            recentAppsJob = null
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
        const val DEBOUNCE_REFRESH_MS = 300L
        const val RECENT_WINDOW_MS = 12L * 3600_000L
        const val MAX_RECENT_PACKAGES = 16
        const val SYSTEM_UI_PACKAGE = "com.android.systemui"
    }
}
