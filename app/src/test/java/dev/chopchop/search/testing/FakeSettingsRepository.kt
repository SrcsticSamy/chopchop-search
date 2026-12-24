package dev.chopchop.search.testing

import dev.chopchop.search.data.GestureSensitivity
import dev.chopchop.search.data.GestureType
import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.data.SettingsRepository
import dev.chopchop.search.data.ThemeMode
import dev.chopchop.search.data.UsageStats
import dev.chopchop.search.data.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Shared fake [SettingsRepository] for unit and Robolectric UI tests.
 */
class FakeSettingsRepository(
    initialSettings: UserSettings = UserSettings(),
    initialAppUsage: Map<String, UsageStats> = emptyMap(),
    initialSettingUsage: Map<String, UsageStats> = emptyMap(),
    initialContactUsage: Map<Long, UsageStats> = emptyMap(),
) : SettingsRepository {
    private val _userSettings = MutableStateFlow(initialSettings)
    override val userSettings: Flow<UserSettings> = _userSettings

    override val currentSettings: UserSettings
        get() = _userSettings.value

    private val _appUsage = MutableStateFlow(initialAppUsage)
    override val appUsage: Flow<Map<String, UsageStats>> = _appUsage

    private val _settingUsage = MutableStateFlow(initialSettingUsage)
    override val settingUsage: Flow<Map<String, UsageStats>> = _settingUsage

    private val _contactUsage = MutableStateFlow(initialContactUsage)
    override val contactUsage: Flow<Map<Long, UsageStats>> = _contactUsage

    var clearUsageHistoryCallCount: Int = 0
        private set

    private var lastAppTimestamp = 0L
    private var lastSettingTimestamp = 0L
    private var lastContactTimestamp = 0L

    override suspend fun updateGesture(gesture: GestureType) {
        _userSettings.update { it.copy(selectedGesture = gesture) }
    }

    override suspend fun updateSensitivity(sensitivity: GestureSensitivity) {
        _userSettings.update { it.copy(sensitivity = sensitivity) }
    }

    override suspend fun toggleCategory(
        category: SearchCategory,
        enabled: Boolean,
    ) {
        _userSettings.update { current ->
            val set = current.enabledCategories.toMutableSet()
            if (enabled) set.add(category) else set.remove(category)
            current.copy(enabledCategories = set)
        }
    }

    override suspend fun updateThemeMode(themeMode: ThemeMode) {
        _userSettings.update { it.copy(themeMode = themeMode) }
    }

    override suspend fun updateDynamicColor(enabled: Boolean) {
        _userSettings.update { it.copy(dynamicColor = enabled) }
    }

    override suspend fun updateOnboardingCompleted(completed: Boolean) {
        _userSettings.update { it.copy(hasCompletedOnboarding = completed) }
    }

    override suspend fun recordAppLaunch(
        packageName: String,
        timestamp: Long,
    ) {
        val effectiveTimestamp = maxOf(lastAppTimestamp + 1, timestamp)
        lastAppTimestamp = effectiveTimestamp
        _appUsage.update { current ->
            val existing = current[packageName] ?: UsageStats()
            val updated =
                existing.copy(
                    launchCount = existing.launchCount + 1,
                    lastLaunchedAtMillis = effectiveTimestamp,
                )
            current + (packageName to updated)
        }
    }

    override suspend fun recordSettingLaunch(
        settingId: String,
        timestamp: Long,
    ) {
        val effectiveTimestamp = maxOf(lastSettingTimestamp + 1, timestamp)
        lastSettingTimestamp = effectiveTimestamp
        _settingUsage.update { current ->
            val existing = current[settingId] ?: UsageStats()
            val updated =
                existing.copy(
                    launchCount = existing.launchCount + 1,
                    lastLaunchedAtMillis = effectiveTimestamp,
                )
            current + (settingId to updated)
        }
    }

    override suspend fun recordContactUse(
        contactId: Long,
        timestamp: Long,
    ) {
        val effectiveTimestamp = maxOf(lastContactTimestamp + 1, timestamp)
        lastContactTimestamp = effectiveTimestamp
        _contactUsage.update { current ->
            val existing = current[contactId] ?: UsageStats()
            val updated =
                existing.copy(
                    launchCount = existing.launchCount + 1,
                    lastLaunchedAtMillis = effectiveTimestamp,
                )
            current + (contactId to updated)
        }
    }

    override suspend fun clearUsageHistory() {
        clearUsageHistoryCallCount++
        _appUsage.value = emptyMap()
        _settingUsage.value = emptyMap()
        _contactUsage.value = emptyMap()
    }

    override suspend fun setAppHidden(
        packageName: String,
        hidden: Boolean,
    ) {
        _userSettings.update { current ->
            val updated =
                if (hidden) {
                    current.hiddenApps + packageName
                } else {
                    current.hiddenApps - packageName
                }
            current.copy(hiddenApps = updated)
        }
    }

    override suspend fun updateHiddenApps(hiddenApps: Set<String>) {
        _userSettings.update { current ->
            current.copy(hiddenApps = hiddenApps)
        }
    }
}
