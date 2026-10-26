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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Concrete implementation of [AppRepository] using Android's [LauncherApps] API.
 *
 * Scoped application discovery without requiring QUERY_ALL_PACKAGES permission.
 * Observes package install/uninstall/change lifecycle events via [LauncherApps.Callback]
 * to keep an in-memory [StateFlow] index up to date.
 *
 * FE Analogy: Real-time event-driven data store subscription (e.g., WebSocket or
 * broadcast listener pushing updates to Redux/Zustand store).
 */
class LauncherAppsRepository(
    private val context: Context,
    private val coroutineScope: CoroutineScope = CoroutineScope(Dispatchers.Default + SupervisorJob()),
) : AppRepository {
    private val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps

    private val _installedApps = MutableStateFlow<List<AppItem>>(emptyList())
    override val installedApps: StateFlow<List<AppItem>> = _installedApps.asStateFlow()

    private val callback =
        object : LauncherApps.Callback() {
            override fun onPackageAdded(
                packageName: String,
                user: UserHandle,
            ) {
                refreshApps()
            }

            override fun onPackageRemoved(
                packageName: String,
                user: UserHandle,
            ) {
                refreshApps()
            }

            override fun onPackageChanged(
                packageName: String,
                user: UserHandle,
            ) {
                refreshApps()
            }

            override fun onPackagesAvailable(
                packageNames: Array<out String>?,
                user: UserHandle,
                replacing: Boolean,
            ) {
                refreshApps()
            }

            override fun onPackagesUnavailable(
                packageNames: Array<out String>?,
                user: UserHandle,
                replacing: Boolean,
            ) {
                refreshApps()
            }
        }

    init {
        try {
            launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        } catch (_: Exception) {
            // Graceful fallback for non-standard environments
        }
        refreshApps()
    }

    override fun refreshApps() {
        coroutineScope.launch(Dispatchers.Default) {
            val apps = queryInstalledApps()
            _installedApps.value = apps
        }
    }

    override fun launchApp(appItem: AppItem): Boolean =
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
        } catch (_: Exception) {
            false
        }

    private fun queryInstalledApps(): List<AppItem> =
        try {
            val userHandle = Process.myUserHandle()
            val activityList: List<LauncherActivityInfo> =
                launcherApps.getActivityList(null, userHandle) ?: emptyList()

            activityList
                .filter { it.applicationInfo.packageName != context.packageName }
                .map { info ->
                    AppItem(
                        label = info.label?.toString() ?: info.applicationInfo.packageName,
                        packageName = info.applicationInfo.packageName,
                        className = info.componentName.className,
                        icon = runCatching { info.getBadgedIcon(0) }.getOrNull(),
                    )
                }.sortedBy { it.label.lowercase() }
        } catch (_: Exception) {
            emptyList()
        }

    /**
     * Unregisters the [LauncherApps.Callback] to prevent memory leaks.
     */
    fun unregister() {
        try {
            launcherApps.unregisterCallback(callback)
        } catch (_: Exception) {
            // Already unregistered or unavailable
        }
    }

    companion object {
        @Volatile
        private var instance: LauncherAppsRepository? = null

        fun getInstance(context: Context): LauncherAppsRepository =
            instance ?: synchronized(this) {
                instance ?: LauncherAppsRepository(context.applicationContext).also { instance = it }
            }
    }
}
