package dev.chopchop.search.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.io.IOException

val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "user_settings")

interface SettingsRepository {
    val userSettings: Flow<UserSettings>

    val currentSettings: UserSettings
        get() = UserSettings()

    val appUsage: Flow<Map<String, UsageStats>>
        get() = kotlinx.coroutines.flow.emptyFlow()

    suspend fun updateGesture(gesture: GestureType)

    suspend fun updateSensitivity(sensitivity: GestureSensitivity)

    suspend fun toggleCategory(
        category: SearchCategory,
        enabled: Boolean,
    )

    suspend fun updateThemeMode(themeMode: ThemeMode)

    suspend fun updateDynamicColor(enabled: Boolean)

    suspend fun updateOnboardingCompleted(completed: Boolean)

    suspend fun recordAppLaunch(
        packageName: String,
        timestamp: Long = System.currentTimeMillis(),
    ) {}

    object Keys {
        val GESTURE_TYPE = stringPreferencesKey("gesture_type")
        val GESTURE_SENSITIVITY = stringPreferencesKey("gesture_sensitivity")
        val ENABLED_CATEGORIES = stringSetPreferencesKey("enabled_categories")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val HAS_COMPLETED_ONBOARDING = booleanPreferencesKey("has_completed_onboarding")
        val APP_USAGE = stringSetPreferencesKey("app_usage")
    }

    companion object {
        fun create(context: Context): SettingsRepository = DataStoreSettingsRepository.getInstance(context)
    }
}

class DataStoreSettingsRepository(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {
    @Volatile
    override var currentSettings: UserSettings = UserSettings()
        private set

    private var warmStateFlow: StateFlow<UserSettings>? = null
    private var warmAppUsageFlow: StateFlow<Map<String, UsageStats>>? = null

    private val coldUserSettings: Flow<UserSettings> =
        dataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }.map { preferences ->
                mapPreferencesToUserSettings(preferences)
            }.distinctUntilChanged()

    private val coldAppUsage: Flow<Map<String, UsageStats>> =
        dataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }.map { preferences ->
                mapPreferencesToAppUsage(preferences)
            }.distinctUntilChanged()

    override val userSettings: Flow<UserSettings>
        get() = warmStateFlow ?: coldUserSettings

    override val appUsage: Flow<Map<String, UsageStats>>
        get() = warmAppUsageFlow ?: coldAppUsage

    internal fun initWarmFlow(scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)) {
        if (warmStateFlow == null) {
            warmStateFlow =
                coldUserSettings.stateIn(
                    scope = scope,
                    started = SharingStarted.Eagerly,
                    initialValue = currentSettings,
                )
        }
        if (warmAppUsageFlow == null) {
            warmAppUsageFlow =
                coldAppUsage.stateIn(
                    scope = scope,
                    started = SharingStarted.Eagerly,
                    initialValue = emptyMap(),
                )
        }
    }

    override suspend fun updateGesture(gesture: GestureType) {
        dataStore.edit { preferences ->
            preferences[SettingsRepository.Keys.GESTURE_TYPE] = gesture.name
        }
    }

    override suspend fun updateSensitivity(sensitivity: GestureSensitivity) {
        dataStore.edit { preferences ->
            preferences[SettingsRepository.Keys.GESTURE_SENSITIVITY] = sensitivity.name
        }
    }

    override suspend fun toggleCategory(
        category: SearchCategory,
        enabled: Boolean,
    ) {
        dataStore.edit { preferences ->
            val currentCategories =
                preferences[SettingsRepository.Keys.ENABLED_CATEGORIES]
                    ?: SearchCategory.entries.map { it.name }.toSet()
            val updated =
                if (enabled) {
                    currentCategories + category.name
                } else {
                    currentCategories - category.name
                }
            preferences[SettingsRepository.Keys.ENABLED_CATEGORIES] = updated
        }
    }

    override suspend fun updateThemeMode(themeMode: ThemeMode) {
        dataStore.edit { preferences ->
            preferences[SettingsRepository.Keys.THEME_MODE] = themeMode.name
        }
    }

    override suspend fun updateDynamicColor(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[SettingsRepository.Keys.DYNAMIC_COLOR] = enabled
        }
    }

    override suspend fun updateOnboardingCompleted(completed: Boolean) {
        dataStore.edit { preferences ->
            preferences[SettingsRepository.Keys.HAS_COMPLETED_ONBOARDING] = completed
        }
    }

    override suspend fun recordAppLaunch(
        packageName: String,
        timestamp: Long,
    ) {
        dataStore.edit { preferences ->
            val currentSet = preferences[SettingsRepository.Keys.APP_USAGE] ?: emptySet()
            val usageMap = HashMap<String, Pair<Int, Long>>(currentSet.size + 1)
            for (entry in currentSet) {
                val parts = entry.split(':')
                if (parts.size >= 3) {
                    val pkg = parts[0]
                    val count = parts[1].toIntOrNull() ?: 0
                    val ts = parts[2].toLongOrNull() ?: 0L
                    usageMap[pkg] = Pair(count, ts)
                }
            }

            val existing = usageMap[packageName]
            val newCount = (existing?.first ?: 0) + 1
            usageMap[packageName] = Pair(newCount, timestamp)

            // Cap to 100 most recently launched entries (drop oldest by timestamp)
            val topEntries =
                if (usageMap.size > 100) {
                    usageMap.entries
                        .sortedByDescending { it.value.second }
                        .take(100)
                } else {
                    usageMap.entries
                }

            val newSet = HashSet<String>(topEntries.size)
            for (e in topEntries) {
                newSet.add("${e.key}:${e.value.first}:${e.value.second}")
            }

            preferences[SettingsRepository.Keys.APP_USAGE] = newSet
        }
    }

    private fun mapPreferencesToUserSettings(preferences: Preferences): UserSettings {
        val gesture =
            preferences[SettingsRepository.Keys.GESTURE_TYPE]?.let { name ->
                runCatching { GestureType.valueOf(name) }.getOrNull()
            } ?: GestureType.DOUBLE_CHOP

        val sensitivity =
            preferences[SettingsRepository.Keys.GESTURE_SENSITIVITY]?.let { name ->
                runCatching { GestureSensitivity.valueOf(name) }.getOrNull()
            } ?: GestureSensitivity.MEDIUM

        val enabledCategories =
            preferences[SettingsRepository.Keys.ENABLED_CATEGORIES]?.let { names ->
                names
                    .mapNotNull { name ->
                        runCatching { SearchCategory.valueOf(name) }.getOrNull()
                    }.toSet()
            } ?: SearchCategory.entries.toSet()

        val themeMode =
            preferences[SettingsRepository.Keys.THEME_MODE]?.let { name ->
                runCatching { ThemeMode.valueOf(name) }.getOrNull()
            } ?: ThemeMode.SYSTEM

        val dynamicColor = preferences[SettingsRepository.Keys.DYNAMIC_COLOR] ?: true
        val hasCompletedOnboarding = preferences[SettingsRepository.Keys.HAS_COMPLETED_ONBOARDING] ?: false

        val settings =
            UserSettings(
                selectedGesture = gesture,
                sensitivity = sensitivity,
                enabledCategories = enabledCategories,
                themeMode = themeMode,
                dynamicColor = dynamicColor,
                hasCompletedOnboarding = hasCompletedOnboarding,
            )
        currentSettings = settings
        return settings
    }

    private fun mapPreferencesToAppUsage(preferences: Preferences): Map<String, UsageStats> {
        val appUsageSet = preferences[SettingsRepository.Keys.APP_USAGE] ?: return emptyMap()
        val map = LinkedHashMap<String, UsageStats>(appUsageSet.size)
        for (entry in appUsageSet) {
            val parts = entry.split(':')
            if (parts.size >= 3) {
                val pkg = parts[0]
                val count = parts[1].toIntOrNull() ?: 0
                val lastTimestamp = parts[2].toLongOrNull() ?: 0L
                map[pkg] = UsageStats(launchCount = count, lastLaunchedAtMillis = lastTimestamp)
            }
        }
        return map
    }

    companion object {
        @Volatile
        private var instance: DataStoreSettingsRepository? = null

        fun getInstance(
            context: Context,
            scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        ): DataStoreSettingsRepository =
            instance ?: synchronized(this) {
                instance ?: DataStoreSettingsRepository(
                    (context.applicationContext ?: context).settingsDataStore,
                ).also { repo ->
                    repo.initWarmFlow(scope)
                    instance = repo
                }
            }
    }
}
