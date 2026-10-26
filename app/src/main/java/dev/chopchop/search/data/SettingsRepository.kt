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

/**
 * Repository interface contract for reading and mutating user settings.
 *
 * FE Analogy: Repository acts as a reactive storage adapter / service layer,
 * exposing observables (Flow) and async setter actions.
 */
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
}

/**
 * Jetpack DataStore implementation of [SettingsRepository].
 *
 * FE Analogy: Like wrapping localStorage or IndexedDB with RxJS Observables
 * to push state changes to subscribers reactively.
 */
class DataStoreSettingsRepository(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {
    private object Keys {
        val GESTURE_TYPE = stringPreferencesKey("gesture_type")
        val SENSITIVITY = stringPreferencesKey("sensitivity")
        val ENABLED_CATEGORIES = stringSetPreferencesKey("enabled_categories")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
    }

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
            preferences[Keys.GESTURE_TYPE] = gesture.name
        }
    }

    override suspend fun updateSensitivity(sensitivity: GestureSensitivity) {
        dataStore.edit { preferences ->
            preferences[Keys.SENSITIVITY] = sensitivity.name
        }
    }

    override suspend fun toggleCategory(
        category: SearchCategory,
        enabled: Boolean,
    ) {
        dataStore.edit { preferences ->
            val currentRaw = preferences[Keys.ENABLED_CATEGORIES]
            val currentSet =
                if (currentRaw == null) {
                    SearchCategory.entries.map { it.name }.toMutableSet()
                } else {
                    currentRaw.toMutableSet()
                }

            if (enabled) {
                currentSet.add(category.name)
            } else {
                currentSet.remove(category.name)
            }
            preferences[Keys.ENABLED_CATEGORIES] = currentSet
        }
    }

    override suspend fun updateThemeMode(themeMode: ThemeMode) {
        dataStore.edit { preferences ->
            preferences[Keys.THEME_MODE] = themeMode.name
        }
    }

    override suspend fun updateDynamicColor(enabled: Boolean) {
        dataStore.edit { preferences ->
            preferences[Keys.DYNAMIC_COLOR] = enabled
        }
    }

    private fun mapPreferencesToUserSettings(preferences: Preferences): UserSettings {
        val gestureName = preferences[Keys.GESTURE_TYPE]
        val gesture =
            gestureName?.let {
                runCatching { GestureType.valueOf(it) }.getOrNull()
            } ?: GestureType.DOUBLE_CHOP

        val sensitivityName = preferences[Keys.SENSITIVITY]
        val sensitivity =
            sensitivityName?.let {
                runCatching { GestureSensitivity.valueOf(it) }.getOrNull()
            } ?: GestureSensitivity.MEDIUM

        val categoriesRaw = preferences[Keys.ENABLED_CATEGORIES]
        val categories =
            if (categoriesRaw != null) {
                categoriesRaw
                    .mapNotNull { name ->
                        runCatching { SearchCategory.valueOf(name) }.getOrNull()
                    }.toSet()
            } else {
                setOf(SearchCategory.APPS, SearchCategory.CONTACTS, SearchCategory.FILES)
            }

        val themeName = preferences[Keys.THEME_MODE]
        val themeMode =
            themeName?.let {
                runCatching { ThemeMode.valueOf(it) }.getOrNull()
            } ?: ThemeMode.SYSTEM

        val dynamicColor = preferences[Keys.DYNAMIC_COLOR] ?: true

        return UserSettings(
            selectedGesture = gesture,
            sensitivity = sensitivity,
            enabledCategories = categories,
            themeMode = themeMode,
            dynamicColor = dynamicColor,
        )
    }
}
