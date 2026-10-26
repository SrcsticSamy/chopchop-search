package dev.chopchop.search.search

import kotlinx.coroutines.flow.StateFlow

/**
 * Repository interface contract for querying and launching installed applications.
 *
 * FE Analogy: Reactive API client or service layer exposing an observable store
 * of items and mutation/dispatch actions.
 */
interface AppRepository {
    /**
     * Hot reactive stream of all installed launchable applications, kept up to date
     * via system package broadcasts and callbacks.
     */
    val installedApps: StateFlow<List<AppItem>>

    /**
     * Triggers a system activity launch intent for the requested application.
     *
     * @param appItem The application to launch.
     * @return True if the launch intent was successfully dispatched; false otherwise.
     */
    fun launchApp(appItem: AppItem): Boolean

    /**
     * Forces an asynchronous re-query of installed applications.
     */
    fun refreshApps()
}
