package dev.chopchop.search.testing

import android.os.Bundle
import dev.chopchop.search.search.AppItem
import dev.chopchop.search.search.CatalogSnapshot
import dev.chopchop.search.search.ContactItem
import dev.chopchop.search.search.FileItem
import dev.chopchop.search.search.SearchCatalog
import dev.chopchop.search.search.SearchEngine
import dev.chopchop.search.search.SettingItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Shared fake [SearchCatalog] for unit and Robolectric UI tests.
 */
class FakeSearchCatalog(
    initialApps: List<AppItem> = emptyList(),
    initialSettings: List<SettingItem> = emptyList(),
    initialContacts: List<ContactItem> = emptyList(),
    initialFiles: List<FileItem> = emptyList(),
    initialRecentPackages: List<String> = emptyList(),
) : SearchCatalog {
    private val _snapshot =
        MutableStateFlow(
            CatalogSnapshot(
                apps = initialApps,
                settings = initialSettings,
                contacts = initialContacts,
                files = initialFiles,
                recentPackages = initialRecentPackages,
            ),
        )
    override val snapshot: StateFlow<CatalogSnapshot> = _snapshot.asStateFlow()

    val launchedApps = mutableListOf<AppItem>()
    val launchedAppOptions = mutableListOf<Bundle?>()
    val launchedSettings = mutableListOf<SettingItem>()
    val dialedContacts = mutableListOf<ContactItem>()
    val messagedContacts = mutableListOf<ContactItem>()
    val openedFiles = mutableListOf<FileItem>()
    val deepFiles = mutableListOf<FileItem>()

    var warmUpCount = 0
        private set
    var refreshIfNeededCount = 0
        private set
    var forceRefreshCount = 0
        private set

    fun setApps(apps: List<AppItem>) {
        _snapshot.update { it.copy(apps = apps) }
    }

    fun setRecentPackages(pkgs: List<String>) {
        _snapshot.update { it.copy(recentPackages = pkgs) }
    }

    fun setSettings(items: List<SettingItem>) {
        _snapshot.update { it.copy(settings = items) }
    }

    fun setContacts(contacts: List<ContactItem>) {
        _snapshot.update { it.copy(contacts = contacts) }
    }

    fun setFiles(files: List<FileItem>) {
        _snapshot.update { it.copy(files = files) }
    }

    override fun warmUp() {
        warmUpCount++
    }

    override fun refreshIfNeeded() {
        refreshIfNeededCount++
    }

    override fun forceRefresh() {
        forceRefreshCount++
    }

    override suspend fun searchMoreFiles(
        query: String,
        maxResults: Int,
    ): List<FileItem> =
        if (deepFiles.isNotEmpty()) {
            SearchEngine.filterFiles(deepFiles, query, maxResults)
        } else {
            super.searchMoreFiles(query, maxResults)
        }

    override fun launchApp(app: AppItem): Boolean {
        launchedApps.add(app)
        return true
    }

    override fun launchApp(
        app: AppItem,
        launchOptions: Bundle?,
    ): Boolean {
        launchedAppOptions.add(launchOptions)
        return launchApp(app)
    }

    override fun launchSetting(setting: SettingItem): Boolean {
        launchedSettings.add(setting)
        return true
    }

    override fun dialContact(contact: ContactItem): Boolean {
        dialedContacts.add(contact)
        return true
    }

    override fun messageContact(contact: ContactItem): Boolean {
        messagedContacts.add(contact)
        return true
    }

    override fun openFile(file: FileItem): Boolean {
        openedFiles.add(file)
        return true
    }
}
