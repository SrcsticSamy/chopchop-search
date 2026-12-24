package dev.chopchop.search.search

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import android.provider.Settings
import dev.chopchop.search.diagnostics.DiagnosticsLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "SystemSettingsRepo"

private val KEYWORD_SPLIT_REGEX = Regex("[\\s\\-_/]+")
private val CAMEL_CASE_SPLIT_REGEX = Regex("(?<=[a-z])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])")
private const val CACHE_FILE_NAME = "discovered_settings_v2.cache"
private const val LEGACY_CACHE_FILE_NAME = "discovered_settings_v1.cache"
private const val CACHE_VERSION_PREFIX = "v2"
private const val SETTINGS_SUMMARY = "System Settings"
private const val DEFAULT_SETTINGS_PACKAGE = "com.android.settings"
private const val SETTINGS_SHORTCUT_CATEGORY = "com.android.settings.SHORTCUT"
private const val MIN_KEYWORD_LENGTH = 2

private val EXACT_EXCLUDED_SHORT_NAMES =
    setOf(
        "Settings",
        "SubSettings",
        "SettingsActivity",
        "SettingsHomepageActivity",
        "DeepLinkHomepageActivity",
    )

private val EXCLUDED_CLASS_NAME_SUBSTRINGS =
    listOf(
        "picker",
        "dialog",
        "confirm",
        "trampoline",
        "springboard",
        "shortcut",
        "setup",
        "suw",
        "enroll",
        "chooselock",
        "confirmlock",
        "credential",
        "appnotification",
        "channelnotification",
        "bubblenotification",
        "installedappdetails",
        "appinfo",
        "appstorage",
        "appmemory",
        "appops",
        "managepermissions",
        "accountsync",
        "manageaccounts",
        "addaccount",
        "devicedetail",
        "networkdetails",
        "wificalling",
        "mobilenetworkactivity",
        "tetherprovisioning",
        "resetnetwork",
        "factoryreset",
        "masterclear",
        "cryptkeeper",
        "fallbackhome",
        "testingsettings",
        "license",
        "bugreport",
        "redaction",
    )

/**
 * System settings source adapter backing [SearchCatalog], managing standard AOSP settings
 * and dynamic sub-settings discovery with runtime intent validation.
 */
internal class DeviceSystemSettingsRepository(
    private val context: Context,
    private val coroutineScope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val intentValidator: (SettingItem) -> Boolean = { item ->
        runCatching {
            val intent = item.createIntent()
            val flags = if (intent.component != null) 0 else PackageManager.MATCH_DEFAULT_ONLY
            context.packageManager.resolveActivity(intent, flags) != null
        }.getOrDefault(false)
    },
    private val dynamicDiscoverer: (PackageManager, String) -> List<SettingItem> = ::discoverSubSettingsActivities,
) {
    private val _settings = MutableStateFlow<List<SettingItem>>(emptyList())
    val settings: StateFlow<List<SettingItem>> = _settings.asStateFlow()

    private val isRefreshing = AtomicBoolean(false)

    fun launchSetting(item: SettingItem): Boolean =
        runCatching {
            val intent = item.createIntent()
            context.startActivity(intent)
            true
        }.onFailure { e ->
            DiagnosticsLogger.warn(TAG, "Failed launching setting ${item.id}: ${e.message}")
        }.getOrDefault(false)

    fun refreshSettings() {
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
                        if (dynamicDiscoverer == ::discoverSubSettingsActivities) {
                            getOrFetchDiscoveredSettings(packageManager, settingsPackageName)
                        } else {
                            dynamicDiscoverer(packageManager, settingsPackageName)
                        }
                    }.onFailure { e ->
                        if (e is CancellationException) throw e
                        DiagnosticsLogger.warn(TAG, "Sub-settings discovery failed: ${e.message}")
                    }.getOrDefault(emptyList())

                // 3. Merge, deduplicate, and validate runtime resolution
                val validated =
                    mergeAndValidateSettings(
                        staticCatalog = staticEntries,
                        discoveredItems = discoveredEntries,
                        intentValidator = intentValidator,
                    )

                _settings.value = validated
            } finally {
                isRefreshing.set(false)
            }
        }
    }

    private fun getOrFetchDiscoveredSettings(
        packageManager: PackageManager,
        settingsPackageName: String,
    ): List<SettingItem> {
        val cacheDir =
            runCatching { context.cacheDir }.getOrNull()
                ?: return discoverSubSettingsActivities(packageManager, settingsPackageName)

        runCatching { File(cacheDir, LEGACY_CACHE_FILE_NAME).delete() }
        val cacheFile = File(cacheDir, CACHE_FILE_NAME)
        val cacheKey =
            runCatching {
                val packageInfo = getPackageInfoCompat(packageManager, settingsPackageName, 0)
                "$CACHE_VERSION_PREFIX|$settingsPackageName|${packageInfo.longVersionCode}|${Locale.getDefault().toLanguageTag()}"
            }.getOrNull()

        if (cacheKey != null) {
            val cached = readCachedSettings(cacheFile, cacheKey)
            if (cached != null) {
                return cached
            }
        }

        val discovered = discoverSubSettingsActivities(packageManager, settingsPackageName)
        if (cacheKey != null && discovered.isNotEmpty()) {
            writeCachedSettings(cacheFile, cacheKey, discovered)
        }
        return discovered
    }

    private fun readCachedSettings(
        cacheFile: File,
        expectedKey: String,
    ): List<SettingItem>? =
        runCatching {
            if (!cacheFile.exists() || !cacheFile.isFile) return null
            DataInputStream(BufferedInputStream(FileInputStream(cacheFile))).use { dis ->
                val header = dis.readUTF()
                if (header != expectedKey) return null
                val count = dis.readInt()
                if (count < 0) return null
                val result = ArrayList<SettingItem>(count)
                for (i in 0 until count) {
                    val id = dis.readUTF()
                    val title = dis.readUTF()
                    val intentAction = dis.readUTF().ifEmpty { null }
                    val pkg = dis.readUTF().ifEmpty { null }
                    val cls = dis.readUTF().ifEmpty { null }
                    val kwCount = dis.readInt()
                    if (kwCount < 0) return null
                    val keywords = ArrayList<String>(kwCount)
                    for (j in 0 until kwCount) {
                        keywords.add(dis.readUTF())
                    }
                    result.add(
                        SettingItem(
                            id = id,
                            title = title,
                            summary = SETTINGS_SUMMARY,
                            intentAction = intentAction,
                            packageName = pkg,
                            className = cls,
                            keywords = keywords,
                            isExported = true,
                        ),
                    )
                }
                result
            }
        }.getOrNull()

    private fun writeCachedSettings(
        cacheFile: File,
        key: String,
        items: List<SettingItem>,
    ) {
        runCatching {
            val parentDir = cacheFile.parentFile ?: return
            if (!parentDir.exists()) {
                parentDir.mkdirs()
            }
            val tempFile = File(parentDir, "${cacheFile.name}.tmp")
            DataOutputStream(BufferedOutputStream(FileOutputStream(tempFile))).use { dos ->
                dos.writeUTF(key)
                dos.writeInt(items.size)
                for (item in items) {
                    dos.writeUTF(item.id)
                    dos.writeUTF(item.title)
                    dos.writeUTF(item.intentAction ?: "")
                    dos.writeUTF(item.packageName ?: "")
                    dos.writeUTF(item.className ?: "")
                    dos.writeInt(item.keywords.size)
                    for (kw in item.keywords) {
                        dos.writeUTF(kw)
                    }
                }
                dos.flush()
            }
            if (!tempFile.renameTo(cacheFile)) {
                tempFile.copyTo(cacheFile, overwrite = true)
                tempFile.delete()
            }
        }
    }

    companion object {
        private fun getPackageInfoCompat(
            packageManager: PackageManager,
            packageName: String,
            flags: Int,
        ) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageInfo(
                packageName,
                PackageManager.PackageInfoFlags.of(flags.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, flags)
        }

        private fun queryIntentActivitiesCompat(
            packageManager: PackageManager,
            intent: Intent,
            flags: Int,
        ): List<ResolveInfo> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.queryIntentActivities(
                    intent,
                    PackageManager.ResolveInfoFlags.of(flags.toLong()),
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.queryIntentActivities(intent, flags)
            }

        /**
         * Returns true if [className] looks like a standalone top-level Settings screen
         * rather than a picker, dialog, confirmation, setup flow, or per-app/per-item trampoline.
         */
        internal fun isStandaloneSettingsClassName(className: String): Boolean {
            val shortName = className.substringAfterLast('.')
            if (shortName in EXACT_EXCLUDED_SHORT_NAMES) return false
            val lower = className.lowercase(Locale.ROOT)
            return EXCLUDED_CLASS_NAME_SUBSTRINGS.none { lower.contains(it) }
        }

        /**
         * Resolves the primary host system settings package name.
         */
        internal fun resolveSettingsPackageName(packageManager: PackageManager): String {
            val intent = Intent(Settings.ACTION_SETTINGS)
            val resolveInfo =
                runCatching {
                    packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
                }.getOrNull()
            return resolveInfo?.activityInfo?.packageName ?: DEFAULT_SETTINGS_PACKAGE
        }

        /**
         * Discovers standalone exported sub-settings activities from the target settings package
         * via `ACTION_MAIN` intent-filters (`SHORTCUT`, `CATEGORY_PREFERENCE`, `CATEGORY_DEFAULT`).
         */
        internal fun discoverSubSettingsActivities(
            packageManager: PackageManager,
            settingsPackage: String,
        ): List<SettingItem> =
            try {
                val appLabel =
                    runCatching {
                        val packageInfo = getPackageInfoCompat(packageManager, settingsPackage, 0)
                        packageInfo.applicationInfo?.let {
                            packageManager.getApplicationLabel(it)?.toString()?.trim()
                        }
                    }.getOrNull()

                val categories =
                    listOf(
                        SETTINGS_SHORTCUT_CATEGORY,
                        Intent.CATEGORY_PREFERENCE,
                        Intent.CATEGORY_DEFAULT,
                    )
                val discovered = mutableListOf<SettingItem>()
                val seenClasses = HashSet<String>()

                for (category in categories) {
                    val queryIntent =
                        Intent(Intent.ACTION_MAIN).apply {
                            `package` = settingsPackage
                            addCategory(category)
                        }
                    val resolveInfos =
                        queryIntentActivitiesCompat(
                            packageManager,
                            queryIntent,
                            PackageManager.GET_RESOLVED_FILTER,
                        )
                    for (resolveInfo in resolveInfos) {
                        val activity = resolveInfo.activityInfo ?: continue
                        if (activity.packageName != settingsPackage) continue
                        if (!activity.exported || !activity.enabled) continue
                        if (!activity.permission.isNullOrBlank() || !activity.applicationInfo?.permission.isNullOrBlank()) {
                            continue
                        }

                        val componentState =
                            runCatching {
                                packageManager.getComponentEnabledSetting(ComponentName(settingsPackage, activity.name))
                            }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
                        if (componentState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
                            componentState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER
                        ) {
                            continue
                        }

                        val filter = resolveInfo.filter
                        if (filter != null && (filter.countDataSchemes() > 0 || filter.countDataTypes() > 0)) {
                            continue
                        }

                        if (!isStandaloneSettingsClassName(activity.name)) continue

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

                        if (!seenClasses.add(activity.name)) continue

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
                                summary = SETTINGS_SUMMARY,
                                intentAction = Intent.ACTION_MAIN,
                                packageName = settingsPackage,
                                className = activity.name,
                                keywords = keywords,
                                isExported = true,
                            ),
                        )
                    }
                }
                discovered
            } catch (_: Exception) {
                emptyList()
            }

        /**
         * Merges static catalog entries and dynamically discovered activities,
         * filtering out unresolvable candidate intents via [intentValidator].
         */
        internal fun mergeAndValidateSettings(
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
                val className = item.className
                if (!className.isNullOrBlank() && !isStandaloneSettingsClassName(className)) continue
                val key = "${item.packageName}/${item.className}"
                val titleKey = item.title.lowercase()
                if (!seenKeys.contains(key) && !seenTitles.contains(titleKey)) {
                    result.add(item)
                    seenTitles.add(titleKey)
                    seenKeys.add(key)
                }
            }

            return result
        }

        /**
         * Generates keyword synonyms from activity label and simple name.
         */
        internal fun generateKeywords(
            label: String,
            simpleName: String,
        ): List<String> {
            val keywords = mutableSetOf<String>()
            keywords.add(label.lowercase())
            label.split(KEYWORD_SPLIT_REGEX).filter { it.length >= MIN_KEYWORD_LENGTH }.forEach {
                keywords.add(it.lowercase())
            }
            val camelParts = simpleName.split(CAMEL_CASE_SPLIT_REGEX)
            camelParts.filter { it.length >= MIN_KEYWORD_LENGTH }.forEach {
                keywords.add(it.lowercase())
            }
            return keywords.toList()
        }
    }
}
