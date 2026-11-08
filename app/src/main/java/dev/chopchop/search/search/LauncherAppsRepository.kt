package dev.chopchop.search.search

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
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
                    coroutineContext.ensureActive()
                    _installedApps.value = apps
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
