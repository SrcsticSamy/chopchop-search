package dev.chopchop.search.search

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Concrete implementation of [SystemSettingsRepository] managing standard AOSP settings
 * and dynamic sub-settings discovery with runtime intent validation.
 */
class DeviceSystemSettingsRepository(
    private val context: Context,
    private val coroutineScope: CoroutineScope = CoroutineScope(Dispatchers.Default + SupervisorJob()),
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val intentValidator: (SettingItem) -> Boolean = { item ->
        runCatching {
            val intent = item.createIntent()
            val flags = if (intent.component != null) 0 else PackageManager.MATCH_DEFAULT_ONLY
            context.packageManager.resolveActivity(intent, flags) != null
        }.getOrDefault(false)
    },
    private val dynamicDiscoverer: (PackageManager, String) -> List<SettingItem> = ::discoverSubSettingsActivities,
) : SystemSettingsRepository {
    private val _settings = MutableStateFlow<List<SettingItem>>(emptyList())
    override val settings: StateFlow<List<SettingItem>> = _settings.asStateFlow()

    private val isRefreshing = AtomicBoolean(false)

    @Volatile
    private var lastRefreshTimeMs: Long = 0L

    fun isStale(timeoutMs: Long = 30_000L): Boolean =
        _settings.value.isEmpty() || (android.os.SystemClock.elapsedRealtime() - lastRefreshTimeMs > timeoutMs)

    fun refreshSettingsIfStale(timeoutMs: Long = 30_000L) {
        if (isStale(timeoutMs)) {
            refreshSettings()
        }
    }

    init {
        refreshSettings()
    }

    override fun launchSetting(item: SettingItem): Boolean =
        runCatching {
            val intent = item.createIntent()
            context.startActivity(intent)
            true
        }.getOrDefault(false)

    override fun refreshSettings() {
        if (!isRefreshing.compareAndSet(false, true)) return

        coroutineScope.launch(dispatcher) {
            try {
                val packageManager = context.packageManager
                val settingsPackageName = resolveSettingsPackageName(packageManager)

                // 1. Static catalog entries
                val staticEntries = SystemSettingsCatalog.entries

                // 2. Dynamically discovered exported sub-settings activities
                val discoveredEntries =
                    runCatching {
                        dynamicDiscoverer(packageManager, settingsPackageName)
                    }.getOrDefault(emptyList())

                // 3. Merge, deduplicate, and validate runtime resolution
                val validated =
                    mergeAndValidateSettings(
                        staticCatalog = staticEntries,
                        discoveredItems = discoveredEntries,
                        intentValidator = intentValidator,
                    )

                _settings.value = validated
                lastRefreshTimeMs = android.os.SystemClock.elapsedRealtime()
            } finally {
                isRefreshing.set(false)
            }
        }
    }

    companion object {
        @Volatile
        private var instance: DeviceSystemSettingsRepository? = null

        fun getInstance(context: Context): DeviceSystemSettingsRepository =
            instance ?: synchronized(this) {
                instance ?: DeviceSystemSettingsRepository(context.applicationContext).also {
                    instance = it
                }
            }

        /**
         * Resolves the primary host system settings package name.
         */
        fun resolveSettingsPackageName(packageManager: PackageManager): String {
            val intent = Intent(Settings.ACTION_SETTINGS)
            val resolveInfo =
                runCatching {
                    packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
                }.getOrNull()
            return resolveInfo?.activityInfo?.packageName ?: "com.android.settings"
        }

        /**
         * Discovers exported sub-settings activities from the target settings package.
         */
        fun discoverSubSettingsActivities(
            packageManager: PackageManager,
            settingsPackage: String,
        ): List<SettingItem> {
            return try {
                val packageInfo =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        packageManager.getPackageInfo(
                            settingsPackage,
                            PackageManager.PackageInfoFlags.of(PackageManager.GET_ACTIVITIES.toLong()),
                        )
                    } else {
                        @Suppress("DEPRECATION")
                        packageManager.getPackageInfo(settingsPackage, PackageManager.GET_ACTIVITIES)
                    }

                val activities = packageInfo.activities ?: return emptyList()
                val discovered = mutableListOf<SettingItem>()
                val appLabel =
                    runCatching {
                        packageInfo.applicationInfo?.let {
                            packageManager.getApplicationLabel(it)?.toString()?.trim()
                        }
                    }.getOrNull()

                for (activity in activities) {
                    // Must be exported, enabled, and require zero custom permissions to be launched safely
                    if (!activity.exported || !activity.enabled || !activity.permission.isNullOrBlank()) continue

                    // Must declare an explicit label resource or non-localized label
                    if (activity.labelRes == 0 && activity.nonLocalizedLabel == null) continue

                    val label =
                        runCatching {
                            activity.loadLabel(packageManager)?.toString()?.trim()
                        }.getOrNull()

                    // Exclude empty, raw class/package names, or fallback application label
                    if (label.isNullOrBlank() ||
                        label == settingsPackage ||
                        label == activity.name ||
                        (appLabel != null && label.equals(appLabel, ignoreCase = true))
                    ) {
                        continue
                    }

                    val simpleName =
                        activity.name
                            .substringAfterLast('.')
                            .removeSuffix("Activity")
                            .removeSuffix("Settings")
                    val keywords = generateKeywords(label, simpleName)

                    discovered.add(
                        SettingItem(
                            id = "$settingsPackage/${activity.name}",
                            title = label,
                            summary = "System Settings",
                            packageName = settingsPackage,
                            className = activity.name,
                            keywords = keywords,
                            isExported = true,
                        ),
                    )
                }
                discovered
            } catch (_: Exception) {
                emptyList()
            }
        }

        /**
         * Merges static catalog entries and dynamically discovered activities,
         * filtering out unresolvable candidate intents via [intentValidator].
         */
        fun mergeAndValidateSettings(
            staticCatalog: List<SettingItem>,
            discoveredItems: List<SettingItem>,
            intentValidator: (SettingItem) -> Boolean,
        ): List<SettingItem> {
            val result = mutableListOf<SettingItem>()
            val seenTitles = mutableSetOf<String>()
            val seenKeys = mutableSetOf<String>()

            // 1. Static catalog takes precedence
            for (item in staticCatalog) {
                val key = item.intentAction ?: "${item.packageName}/${item.className}"
                if (intentValidator(item)) {
                    result.add(item)
                    seenTitles.add(item.title.lowercase())
                    seenKeys.add(key)
                }
            }

            // 2. Add dynamically discovered sub-settings that don't duplicate static catalog
            for (item in discoveredItems) {
                val key = "${item.packageName}/${item.className}"
                val titleKey = item.title.lowercase()
                if (!seenKeys.contains(key) && !seenTitles.contains(titleKey)) {
                    if (intentValidator(item)) {
                        result.add(item)
                        seenTitles.add(titleKey)
                        seenKeys.add(key)
                    }
                }
            }

            return result
        }

        /**
         * Generates keyword synonyms from activity label and simple name.
         */
        fun generateKeywords(
            label: String,
            simpleName: String,
        ): List<String> {
            val keywords = mutableSetOf<String>()
            keywords.add(label.lowercase())
            label.split(Regex("[\\s\\-_/]+")).filter { it.length >= 2 }.forEach {
                keywords.add(it.lowercase())
            }
            val camelParts = simpleName.split(Regex("(?<=[a-z])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])"))
            camelParts.filter { it.length >= 2 }.forEach {
                keywords.add(it.lowercase())
            }
            return keywords.toList()
        }
    }
}
