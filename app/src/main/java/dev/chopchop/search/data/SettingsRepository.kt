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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "user_settings")

interface SettingsRepository {
    val userSettings: Flow<UserSettings>

    suspend fun updateGesture(gesture: GestureType)

    suspend fun updateSensitivity(sensitivity: GestureSensitivity)

    suspend fun toggleCategory(
        category: SearchCategory,
        enabled: Boolean,
    )

    suspend fun updateThemeMode(themeMode: ThemeMode)

    suspend fun updateDynamicColor(enabled: Boolean)

    suspend fun updateOnboardingCompleted(completed: Boolean)

    object Keys {
        val GESTURE_TYPE = stringPreferencesKey("gesture_type")
        val GESTURE_SENSITIVITY = stringPreferencesKey("gesture_sensitivity")
        val ENABLED_CATEGORIES = stringSetPreferencesKey("enabled_categories")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val HAS_COMPLETED_ONBOARDING = booleanPreferencesKey("has_completed_onboarding")
    }

    companion object {
        fun create(context: Context): SettingsRepository = DataStoreSettingsRepository(context.settingsDataStore)
    }
}

fun SettingsRepository(dataStore: DataStore<Preferences>): SettingsRepository = DataStoreSettingsRepository(dataStore)

class DataStoreSettingsRepository(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {
    override val userSettings: Flow<UserSettings> =
        dataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }.map { preferences ->
                mapPreferencesToUserSettings(preferences)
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

        return UserSettings(
            selectedGesture = gesture,
            sensitivity = sensitivity,
            enabledCategories = enabledCategories,
            themeMode = themeMode,
            dynamicColor = dynamicColor,
            hasCompletedOnboarding = hasCompletedOnboarding,
        )
    }
}
