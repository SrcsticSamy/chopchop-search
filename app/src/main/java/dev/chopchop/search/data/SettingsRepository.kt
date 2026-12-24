package dev.chopchop.search.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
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
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.io.IOException

val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "user_settings")

interface SettingsRepository {
    val userSettings: Flow<UserSettings>

    val currentSettings: UserSettings
        get() = UserSettings()

    val appUsage: Flow<Map<String, UsageStats>>
        get() = emptyFlow()

    val settingUsage: Flow<Map<String, UsageStats>>
        get() = emptyFlow()

    val contactUsage: Flow<Map<Long, UsageStats>>
        get() = emptyFlow()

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

    suspend fun recordSettingLaunch(
        settingId: String,
        timestamp: Long = System.currentTimeMillis(),
    ) {}

    suspend fun recordContactUse(
        contactId: Long,
        timestamp: Long = System.currentTimeMillis(),
    ) {}

    suspend fun clearUsageHistory() {}

    suspend fun setAppHidden(
        packageName: String,
        hidden: Boolean,
    ) {}

    suspend fun updateHiddenApps(hiddenApps: Set<String>) {}

    object Keys {
        val GESTURE_TYPE = stringPreferencesKey("gesture_type")
        val GESTURE_SENSITIVITY = stringPreferencesKey("gesture_sensitivity")
        val ENABLED_CATEGORIES = stringSetPreferencesKey("enabled_categories")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val HAS_COMPLETED_ONBOARDING = booleanPreferencesKey("has_completed_onboarding")
        val APP_USAGE = stringSetPreferencesKey("app_usage")
        val SETTING_USAGE = stringSetPreferencesKey("setting_usage")
        val CONTACT_USAGE = stringSetPreferencesKey("contact_usage")
        val HIDDEN_APPS = stringSetPreferencesKey("hidden_apps")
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
    private var warmSettingUsageFlow: StateFlow<Map<String, UsageStats>>? = null
    private var warmContactUsageFlow: StateFlow<Map<Long, UsageStats>>? = null

    private val safePreferences: Flow<Preferences> =
        dataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }

    private val coldUserSettings: Flow<UserSettings> =
        safePreferences
            .map(::mapPreferencesToUserSettings)
            .distinctUntilChanged()

    private val coldAppUsage: Flow<Map<String, UsageStats>> =
        safePreferences
            .map { it[SettingsRepository.Keys.APP_USAGE] }
            .distinctUntilChanged()
            .map(UsageStatsSerializer::parse)
            .distinctUntilChanged()

    private val coldSettingUsage: Flow<Map<String, UsageStats>> =
        safePreferences
            .map { it[SettingsRepository.Keys.SETTING_USAGE] }
            .distinctUntilChanged()
            .map(UsageStatsSerializer::parse)
            .distinctUntilChanged()

    private val coldContactUsage: Flow<Map<Long, UsageStats>> =
        safePreferences
            .map { it[SettingsRepository.Keys.CONTACT_USAGE] }
            .distinctUntilChanged()
            .map(UsageStatsSerializer::parseLongKeyed)
            .distinctUntilChanged()

    override val userSettings: Flow<UserSettings>
        get() = warmStateFlow ?: coldUserSettings

    override val appUsage: Flow<Map<String, UsageStats>>
        get() = warmAppUsageFlow ?: coldAppUsage

    override val settingUsage: Flow<Map<String, UsageStats>>
        get() = warmSettingUsageFlow ?: coldSettingUsage

    override val contactUsage: Flow<Map<Long, UsageStats>>
        get() = warmContactUsageFlow ?: coldContactUsage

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
        if (warmSettingUsageFlow == null) {
            warmSettingUsageFlow =
                coldSettingUsage.stateIn(
                    scope = scope,
                    started = SharingStarted.Eagerly,
                    initialValue = emptyMap(),
                )
        }
        if (warmContactUsageFlow == null) {
            warmContactUsageFlow =
                coldContactUsage.stateIn(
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
            preferences[SettingsRepository.Keys.ENABLED_CATEGORIES] =
                if (enabled) currentCategories + category.name else currentCategories - category.name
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
        editUsage(SettingsRepository.Keys.APP_USAGE, packageName, timestamp)
    }

    override suspend fun recordSettingLaunch(
        settingId: String,
        timestamp: Long,
    ) {
        editUsage(SettingsRepository.Keys.SETTING_USAGE, settingId, timestamp)
    }

    override suspend fun recordContactUse(
        contactId: Long,
        timestamp: Long,
    ) {
        editUsage(SettingsRepository.Keys.CONTACT_USAGE, contactId.toString(), timestamp)
    }

    override suspend fun clearUsageHistory() {
        dataStore.edit { preferences ->
            preferences.remove(SettingsRepository.Keys.APP_USAGE)
            preferences.remove(SettingsRepository.Keys.SETTING_USAGE)
            preferences.remove(SettingsRepository.Keys.CONTACT_USAGE)
        }
    }

    override suspend fun setAppHidden(
        packageName: String,
        hidden: Boolean,
    ) {
        dataStore.edit { preferences ->
            val current = preferences[SettingsRepository.Keys.HIDDEN_APPS].orEmpty()
            preferences[SettingsRepository.Keys.HIDDEN_APPS] =
                if (hidden) current + packageName else current - packageName
        }
    }

    override suspend fun updateHiddenApps(hiddenApps: Set<String>) {
        dataStore.edit { preferences ->
            preferences[SettingsRepository.Keys.HIDDEN_APPS] = hiddenApps
        }
    }

    private suspend fun editUsage(
        keyPreference: Preferences.Key<Set<String>>,
        itemKey: String,
        timestamp: Long,
    ) {
        dataStore.edit { preferences: MutablePreferences ->
            preferences[keyPreference] =
                UsageStatsSerializer.record(
                    currentSet = preferences[keyPreference],
                    itemKey = itemKey,
                    timestamp = timestamp,
                )
        }
    }

    private fun mapPreferencesToUserSettings(preferences: Preferences): UserSettings {
        val settings =
            UserSettings(
                selectedGesture =
                    preferences[SettingsRepository.Keys.GESTURE_TYPE]
                        ?.let { parseEnum<GestureType>(it) } ?: GestureType.DOUBLE_CHOP,
                sensitivity =
                    preferences[SettingsRepository.Keys.GESTURE_SENSITIVITY]
                        ?.let { parseEnum<GestureSensitivity>(it) } ?: GestureSensitivity.MEDIUM,
                enabledCategories =
                    preferences[SettingsRepository.Keys.ENABLED_CATEGORIES]
                        ?.mapNotNull { parseEnum<SearchCategory>(it) }
                        ?.toSet() ?: SearchCategory.entries.toSet(),
                themeMode =
                    preferences[SettingsRepository.Keys.THEME_MODE]
                        ?.let { parseEnum<ThemeMode>(it) } ?: ThemeMode.SYSTEM,
                dynamicColor = preferences[SettingsRepository.Keys.DYNAMIC_COLOR] ?: true,
                hasCompletedOnboarding = preferences[SettingsRepository.Keys.HAS_COMPLETED_ONBOARDING] ?: false,
                hiddenApps = preferences[SettingsRepository.Keys.HIDDEN_APPS].orEmpty(),
            )
        currentSettings = settings
        return settings
    }

    private inline fun <reified E : Enum<E>> parseEnum(name: String): E? = runCatching { enumValueOf<E>(name) }.getOrNull()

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
