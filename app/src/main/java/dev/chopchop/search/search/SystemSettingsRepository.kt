package dev.chopchop.search.search

import kotlinx.coroutines.flow.StateFlow

/**
 * Repository interface contract for querying and dispatching direct deep-link actions on system settings.
 */
interface SystemSettingsRepository {
    /**
     * Hot reactive stream of indexed and validated system settings deep-links.
     */
    val settings: StateFlow<List<SettingItem>>

    /**
     * Dispatches the deep-link intent for the requested setting screen.
     *
     * @param item The setting deep-link to launch.
     * @return True if the intent was successfully dispatched; false otherwise.
     */
    fun launchSetting(item: SettingItem): Boolean

    /**
     * Triggers an asynchronous re-indexing and validation sweep of system settings.
     */
    fun refreshSettings()
}
