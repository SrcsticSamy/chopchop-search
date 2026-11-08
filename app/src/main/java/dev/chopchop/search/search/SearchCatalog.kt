package dev.chopchop.search.search

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.io.Closeable

data class CatalogSnapshot(
    val apps: List<AppItem> = emptyList(),
    val settings: List<SettingItem> = emptyList(),
    val contacts: List<ContactItem> = emptyList(),
    val files: List<FileItem> = emptyList(),
)

interface SearchCatalog : Closeable {
    val snapshot: StateFlow<CatalogSnapshot>

    fun warmUp()

    fun refreshIfNeeded()

    fun forceRefresh()

    suspend fun searchMoreFiles(
        query: String,
        maxResults: Int = SearchEngine.MAX_DEEP_SEARCH_FILES,
    ): List<FileItem> = SearchEngine.filterFiles(snapshot.value.files, query, maxResults)

    fun launchApp(app: AppItem): Boolean

    fun launchSetting(setting: SettingItem): Boolean

    fun dialContact(contact: ContactItem): Boolean

    fun messageContact(contact: ContactItem): Boolean

    fun openFile(file: FileItem): Boolean

    override fun close() {}

    companion object {
        const val DEFAULT_STALENESS_TIMEOUT_MS = 30_000L
    }
}

internal interface SearchCatalogBackend : Closeable {
    val apps: StateFlow<List<AppItem>>
    val settings: StateFlow<List<SettingItem>>
    val contacts: StateFlow<List<ContactItem>>
    val files: StateFlow<List<FileItem>>

    fun isContactsDirty(): Boolean

    fun isFilesDirty(): Boolean

    fun refreshApps()

    fun refreshSettings()

    fun refreshContacts()

    fun refreshFiles()

    suspend fun searchMoreFiles(
        query: String,
        maxResults: Int,
    ): List<FileItem>

    fun launchApp(app: AppItem): Boolean

    fun launchSetting(setting: SettingItem): Boolean

    fun dialContact(contact: ContactItem): Boolean

    fun messageContact(contact: ContactItem): Boolean

    fun openFile(file: FileItem): Boolean

    override fun close() {}
}

internal class DefaultSearchCatalog(
    private val backend: SearchCatalogBackend,
    private val clockMs: () -> Long,
    private val stalenessTimeoutMs: Long = SearchCatalog.DEFAULT_STALENESS_TIMEOUT_MS,
    private val coroutineScope: CoroutineScope = CoroutineScope(Dispatchers.Default + SupervisorJob()),
) : SearchCatalog {
    private val refreshLock = Any()
    private var hasWarmStarted: Boolean = false
    private var lastFullRefreshMs: Long = 0L

    override val snapshot: StateFlow<CatalogSnapshot> =
        combine(
            backend.apps,
            backend.settings,
            backend.contacts,
            backend.files,
        ) { apps, settings, contacts, files ->
            CatalogSnapshot(
                apps = apps,
                settings = settings,
                contacts = contacts,
                files = files,
            )
        }.stateIn(
            scope = coroutineScope,
            started = SharingStarted.Eagerly,
            initialValue =
                CatalogSnapshot(
                    apps = backend.apps.value,
                    settings = backend.settings.value,
                    contacts = backend.contacts.value,
                    files = backend.files.value,
                ),
        )

    override fun warmUp() {
        val shouldRefresh =
            synchronized(refreshLock) {
                if (!hasWarmStarted) {
                    hasWarmStarted = true
                    lastFullRefreshMs = clockMs()
                    true
                } else {
                    false
                }
            }
        if (shouldRefresh) {
            refreshAllSources()
        }
    }

    override fun refreshIfNeeded() {
        val now = clockMs()
        val shouldRefreshAll =
            synchronized(refreshLock) {
                val isStale = !hasWarmStarted || (now - lastFullRefreshMs) > stalenessTimeoutMs
                if (isStale) {
                    hasWarmStarted = true
                    lastFullRefreshMs = now
                    true
                } else {
                    false
                }
            }
        if (shouldRefreshAll) {
            refreshAllSources()
        } else {
            if (backend.isContactsDirty()) {
                backend.refreshContacts()
            }
            if (backend.isFilesDirty()) {
                backend.refreshFiles()
            }
        }
    }

    override fun forceRefresh() {
        synchronized(refreshLock) {
            hasWarmStarted = true
            lastFullRefreshMs = clockMs()
        }
        refreshAllSources()
    }

    private fun refreshAllSources() {
        backend.refreshApps()
        backend.refreshSettings()
        backend.refreshContacts()
        backend.refreshFiles()
    }

    override suspend fun searchMoreFiles(
        query: String,
        maxResults: Int,
    ): List<FileItem> = backend.searchMoreFiles(query, maxResults)

    override fun launchApp(app: AppItem): Boolean = backend.launchApp(app)

    override fun launchSetting(setting: SettingItem): Boolean = backend.launchSetting(setting)

    override fun dialContact(contact: ContactItem): Boolean = backend.dialContact(contact)

    override fun messageContact(contact: ContactItem): Boolean = backend.messageContact(contact)

    override fun openFile(file: FileItem): Boolean = backend.openFile(file)

    override fun close() {
        backend.close()
        coroutineScope.cancel()
    }
}

class AndroidSearchCatalog private constructor(
    private val delegate: DefaultSearchCatalog,
) : SearchCatalog by delegate {
    override fun close() {
        delegate.close()
        synchronized(Companion) {
            if (instance === this) {
                instance = null
            }
        }
    }

    companion object {
        @Volatile
        private var instance: SearchCatalog? = null

        fun getInstance(
            context: Context,
            catalogScope: CoroutineScope = CoroutineScope(Dispatchers.Default + SupervisorJob()),
            ioScope: CoroutineScope = CoroutineScope(Dispatchers.Default + SupervisorJob()),
        ): SearchCatalog =
            instance ?: synchronized(this) {
                instance ?: create(
                    appContext = context.applicationContext ?: context,
                    catalogScope = catalogScope,
                    ioScope = ioScope,
                ).also {
                    instance = it
                    it.warmUp()
                }
            }

        private fun create(
            appContext: Context,
            catalogScope: CoroutineScope,
            ioScope: CoroutineScope,
        ): AndroidSearchCatalog {
            val appsRepo = LauncherAppsRepository(appContext, ioScope)
            val settingsRepo = DeviceSystemSettingsRepository(appContext, ioScope)
            val contactsRepo = DeviceContactsRepository(appContext, ioScope)
            val filesRepo = DeviceFileRepository(appContext, ioScope)
            val backend =
                object : SearchCatalogBackend {
                    override val apps: StateFlow<List<AppItem>> = appsRepo.installedApps
                    override val settings: StateFlow<List<SettingItem>> = settingsRepo.settings
                    override val contacts: StateFlow<List<ContactItem>> = contactsRepo.contacts
                    override val files: StateFlow<List<FileItem>> = filesRepo.files

                    override fun isContactsDirty(): Boolean = contactsRepo.isDirty()

                    override fun isFilesDirty(): Boolean = filesRepo.isDirty()

                    override fun refreshApps() = appsRepo.refreshApps()

                    override fun refreshSettings() = settingsRepo.refreshSettings()

                    override fun refreshContacts() = contactsRepo.refreshContacts()

                    override fun refreshFiles() = filesRepo.refreshFiles()

                    override suspend fun searchMoreFiles(
                        query: String,
                        maxResults: Int,
                    ): List<FileItem> = filesRepo.searchMoreFiles(query, maxResults)

                    override fun launchApp(app: AppItem): Boolean = appsRepo.launchApp(app)

                    override fun launchSetting(setting: SettingItem): Boolean = settingsRepo.launchSetting(setting)

                    override fun dialContact(contact: ContactItem): Boolean = contactsRepo.dialContact(contact)

                    override fun messageContact(contact: ContactItem): Boolean = contactsRepo.messageContact(contact)

                    override fun openFile(file: FileItem): Boolean = filesRepo.openFile(file)

                    override fun close() {
                        appsRepo.close()
                        contactsRepo.close()
                        filesRepo.close()
                        ioScope.cancel()
                    }
                }
            return AndroidSearchCatalog(
                DefaultSearchCatalog(
                    backend = backend,
                    clockMs = SystemClock::elapsedRealtime,
                    coroutineScope = catalogScope,
                ),
            )
        }
    }
}
