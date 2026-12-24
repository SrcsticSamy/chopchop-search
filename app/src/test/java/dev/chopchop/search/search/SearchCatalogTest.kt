package dev.chopchop.search.search

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import dev.chopchop.search.data.DataStoreSettingsRepository
import dev.chopchop.search.data.GestureType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

private class FakeCatalogBackend(
    initialApps: List<AppItem> = emptyList(),
    initialSettings: List<SettingItem> = emptyList(),
    initialContacts: List<ContactItem> = emptyList(),
    initialFiles: List<FileItem> = emptyList(),
) : SearchCatalogBackend {
    val mutableApps = MutableStateFlow(initialApps)
    val mutableSettings = MutableStateFlow(initialSettings)
    val mutableContacts = MutableStateFlow(initialContacts)
    val mutableFiles = MutableStateFlow(initialFiles)

    override val apps: StateFlow<List<AppItem>> = mutableApps.asStateFlow()
    override val settings: StateFlow<List<SettingItem>> = mutableSettings.asStateFlow()
    override val contacts: StateFlow<List<ContactItem>> = mutableContacts.asStateFlow()
    override val files: StateFlow<List<FileItem>> = mutableFiles.asStateFlow()

    var contactsDirty: Boolean = false
    var filesDirty: Boolean = false

    var appsRefreshes: Int = 0
    var recentAppsRefreshes: Int = 0
    var settingsRefreshes: Int = 0
    var contactsRefreshes: Int = 0
    var contactsForceRefreshes: Int = 0
    var filesRefreshes: Int = 0
    var filesForceRefreshes: Int = 0
    var closedCount: Int = 0

    val launchedApps = mutableListOf<AppItem>()
    val launchedSettings = mutableListOf<SettingItem>()
    val dialedContacts = mutableListOf<ContactItem>()
    val messagedContacts = mutableListOf<ContactItem>()
    val openedFiles = mutableListOf<FileItem>()
    val searchedMoreFiles = mutableListOf<Pair<String, Int>>()

    override fun isContactsDirty(): Boolean = contactsDirty

    override fun isFilesDirty(): Boolean = filesDirty

    override fun refreshApps() {
        appsRefreshes++
    }

    override fun refreshRecentApps() {
        recentAppsRefreshes++
    }

    override fun refreshSettings() {
        settingsRefreshes++
    }

    override fun refreshContacts(force: Boolean) {
        contactsRefreshes++
        if (force) contactsForceRefreshes++
    }

    override fun refreshFiles(force: Boolean) {
        filesRefreshes++
        if (force) filesForceRefreshes++
    }

    override suspend fun searchMoreFiles(
        query: String,
        maxResults: Int,
    ): List<FileItem> {
        searchedMoreFiles.add(query to maxResults)
        return mutableFiles.value.filter { it.displayName.contains(query, ignoreCase = true) }.take(maxResults)
    }

    override fun launchApp(app: AppItem): Boolean {
        launchedApps.add(app)
        return true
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

    override fun close() {
        closedCount++
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SearchCatalogTest {
    @get:Rule
    val tempFolder: TemporaryFolder = TemporaryFolder()

    @Test
    fun warmUp_refreshesAllFourSourcesOnce_andSubsequentWarmUpCallsAreIdempotent() =
        runTest {
            var nowMs = 1_000L
            val backend = FakeCatalogBackend()
            val catalog =
                DefaultSearchCatalog(
                    backend = backend,
                    clockMs = { nowMs },
                    coroutineScope = backgroundScope,
                )

            catalog.warmUp()

            assertEquals(1, backend.appsRefreshes)
            assertEquals(1, backend.settingsRefreshes)
            assertEquals(1, backend.contactsRefreshes)
            assertEquals(1, backend.filesRefreshes)

            nowMs += 60_000L
            catalog.warmUp()

            assertEquals(1, backend.appsRefreshes)
            assertEquals(1, backend.settingsRefreshes)
            assertEquals(1, backend.contactsRefreshes)
            assertEquals(1, backend.filesRefreshes)
        }

    @Test
    fun refreshIfNeeded_beforeWarmUp_performsInitialFullRefresh() =
        runTest {
            var nowMs = 1_000L
            val backend = FakeCatalogBackend()
            val catalog =
                DefaultSearchCatalog(
                    backend = backend,
                    clockMs = { nowMs },
                    coroutineScope = backgroundScope,
                )

            catalog.refreshIfNeeded()

            assertEquals(1, backend.appsRefreshes)
            assertEquals(1, backend.settingsRefreshes)
            assertEquals(1, backend.contactsRefreshes)
            assertEquals(1, backend.filesRefreshes)

            nowMs += 5_000L
            backend.contactsDirty = false
            backend.filesDirty = false
            catalog.refreshIfNeeded()

            assertEquals(1, backend.appsRefreshes)
            assertEquals(1, backend.settingsRefreshes)
            assertEquals(1, backend.contactsRefreshes)
            assertEquals(1, backend.filesRefreshes)
        }

    @Test
    fun refreshIfNeeded_withinStalenessWindow_refreshesOnlyDirtyContactsOrFiles() =
        runTest {
            var nowMs = 1_000L
            val backend = FakeCatalogBackend()
            val catalog =
                DefaultSearchCatalog(
                    backend = backend,
                    clockMs = { nowMs },
                    coroutineScope = backgroundScope,
                )

            catalog.warmUp()
            assertEquals(1, backend.appsRefreshes)
            assertEquals(1, backend.settingsRefreshes)
            assertEquals(1, backend.contactsRefreshes)
            assertEquals(1, backend.filesRefreshes)

            nowMs = 15_000L
            backend.contactsDirty = true
            backend.filesDirty = false
            catalog.refreshIfNeeded()

            assertEquals(1, backend.appsRefreshes)
            assertEquals(1, backend.settingsRefreshes)
            assertEquals(2, backend.contactsRefreshes)
            assertEquals(1, backend.filesRefreshes)

            nowMs = 20_000L
            backend.contactsDirty = false
            backend.filesDirty = true
            catalog.refreshIfNeeded()

            assertEquals(1, backend.appsRefreshes)
            assertEquals(1, backend.settingsRefreshes)
            assertEquals(2, backend.contactsRefreshes)
            assertEquals(2, backend.filesRefreshes)
        }

    @Test
    fun refreshIfNeeded_afterStalenessTimeoutElapses_doesNotReRunFullAppsRefresh_andForceRefreshDoes() =
        runTest {
            var nowMs = 1_000L
            val backend = FakeCatalogBackend()
            val catalog =
                DefaultSearchCatalog(
                    backend = backend,
                    clockMs = { nowMs },
                    coroutineScope = backgroundScope,
                )

            catalog.warmUp()
            assertEquals(1, backend.appsRefreshes)
            assertEquals(1, backend.recentAppsRefreshes)
            assertEquals(1, backend.settingsRefreshes)
            assertEquals(1, backend.contactsRefreshes)
            assertEquals(1, backend.filesRefreshes)

            nowMs = 31_001L
            backend.contactsDirty = false
            backend.filesDirty = false
            catalog.refreshIfNeeded()

            assertEquals(1, backend.appsRefreshes)
            assertEquals(2, backend.recentAppsRefreshes)
            assertEquals(1, backend.settingsRefreshes)
            assertEquals(1, backend.contactsRefreshes)
            assertEquals(1, backend.filesRefreshes)

            nowMs = 45_000L
            backend.contactsDirty = true
            catalog.refreshIfNeeded()

            assertEquals(1, backend.appsRefreshes)
            assertEquals(3, backend.recentAppsRefreshes)
            assertEquals(1, backend.settingsRefreshes)
            assertEquals(2, backend.contactsRefreshes)
            assertEquals(1, backend.filesRefreshes)

            catalog.forceRefresh()

            assertEquals(2, backend.appsRefreshes)
            assertEquals(4, backend.recentAppsRefreshes)
            assertEquals(2, backend.settingsRefreshes)
            assertEquals(3, backend.contactsRefreshes)
            assertEquals(1, backend.contactsForceRefreshes)
            assertEquals(2, backend.filesRefreshes)
            assertEquals(1, backend.filesForceRefreshes)
        }

    @Test
    fun snapshot_reactivelyUpdatesEachStream_andPreservesUnchangedListReferences_andDelegatesActions() =
        runTest {
            val nowMs = 1_000L
            val initialApps = listOf(AppItem(label = "App1", packageName = "pkg1", className = "cls1"))
            val initialSettings = listOf(SettingItem(id = "s1", title = "Setting1", intentAction = "act1"))
            val initialContacts = listOf(ContactItem(id = 1L, displayName = "Contact1", phoneNumber = "111"))
            val initialFiles =
                listOf(
                    FileItem(
                        id = 1L,
                        displayName = "file1.txt",
                        path = "/sdcard/file1.txt",
                        mimeType = "text/plain",
                        sizeBytes = 10L,
                        parentDirectory = "sdcard",
                        fileType = FileType.DOCUMENT,
                    ),
                )
            val backend =
                FakeCatalogBackend(
                    initialApps = initialApps,
                    initialSettings = initialSettings,
                    initialContacts = initialContacts,
                    initialFiles = initialFiles,
                )
            val catalog =
                DefaultSearchCatalog(
                    backend = backend,
                    clockMs = { nowMs },
                    coroutineScope = CoroutineScope(UnconfinedTestDispatcher(testScheduler)),
                )
            try {
                assertEquals(initialApps, catalog.snapshot.value.apps)
                assertEquals(initialSettings, catalog.snapshot.value.settings)
                assertEquals(initialContacts, catalog.snapshot.value.contacts)
                assertEquals(initialFiles, catalog.snapshot.value.files)

                // Update backend contacts
                val updatedContacts = listOf(ContactItem(id = 2L, displayName = "Contact2", phoneNumber = "222"))
                backend.mutableContacts.value = updatedContacts
                advanceUntilIdle()

                // Verify contacts updated immediately
                assertEquals(updatedContacts, catalog.snapshot.value.contacts)
                // Verify reference identity preserved on unchanged streams (for SearchEngine memoization)
                assertSame(initialApps, catalog.snapshot.value.apps)
                assertSame(initialSettings, catalog.snapshot.value.settings)
                assertSame(initialFiles, catalog.snapshot.value.files)

                // Verify delegation of actions
                val testApp = initialApps[0]
                val testSetting = initialSettings[0]
                val testContact = updatedContacts[0]
                val testFile = initialFiles[0]

                assertTrue(catalog.launchApp(testApp))
                assertEquals(listOf(testApp), backend.launchedApps)

                assertTrue(catalog.launchSetting(testSetting))
                assertEquals(listOf(testSetting), backend.launchedSettings)

                assertTrue(catalog.dialContact(testContact))
                assertEquals(listOf(testContact), backend.dialedContacts)

                assertTrue(catalog.messageContact(testContact))
                assertEquals(listOf(testContact), backend.messagedContacts)

                assertTrue(catalog.openFile(testFile))
                assertEquals(listOf(testFile), backend.openedFiles)

                val searchResults = catalog.searchMoreFiles("file1", 10)
                assertEquals(listOf(testFile), searchResults)
                assertEquals(listOf("file1" to 10), backend.searchedMoreFiles)
            } finally {
                catalog.close()
            }
        }

    @Test
    fun close_closesBackendAndCancelsCatalogScope() =
        runTest {
            val backend = FakeCatalogBackend()
            val scope = CoroutineScope(SupervisorJob())
            val catalog =
                DefaultSearchCatalog(
                    backend = backend,
                    clockMs = { 1_000L },
                    coroutineScope = scope,
                )

            assertTrue(scope.isActive)
            assertEquals(0, backend.closedCount)

            catalog.close()

            assertEquals(1, backend.closedCount)
            assertFalse(scope.isActive)
        }

    @Test
    fun close_ownedChildIoScope_doesNotCancelSharedParentIoScopeUsedBySettingsRepository() =
        runTest {
            val sharedIoScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
            val catalogIoScope = AndroidSearchCatalog.createOwnedChildScope(sharedIoScope)
            val dataStore =
                PreferenceDataStoreFactory.create(
                    scope = sharedIoScope,
                    produceFile = { File(tempFolder.root, "settings.preferences_pb") },
                )
            val settingsRepository = DataStoreSettingsRepository(dataStore)
            val backend =
                object : SearchCatalogBackend by FakeCatalogBackend() {
                    override fun close() {
                        catalogIoScope.cancel()
                    }
                }
            val catalog =
                DefaultSearchCatalog(
                    backend = backend,
                    clockMs = { 1_000L },
                    coroutineScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler)),
                )

            catalog.close()

            assertFalse(catalogIoScope.isActive)
            assertTrue(sharedIoScope.isActive)

            settingsRepository.updateGesture(GestureType.DOUBLE_WRIST_TWIST)
            assertEquals(GestureType.DOUBLE_WRIST_TWIST, settingsRepository.userSettings.first().selectedGesture)
            sharedIoScope.cancel()
        }

    @Test
    fun buildMediaStoreLikeClause_escapesWildcardsAndSplitsMultiTokenQueries() {
        val (blankClause, blankArgs) = buildMediaStoreLikeClause("   ")
        assertEquals("", blankClause)
        assertEquals(0, blankArgs.size)

        val (singleClause, singleArgs) = buildMediaStoreLikeClause("100%_report\\final")
        assertEquals("_display_name LIKE ? ESCAPE '\\'", singleClause)
        assertEquals(listOf("%100\\%\\_report\\\\final%"), singleArgs.toList())

        val (multiClause, multiArgs) = buildMediaStoreLikeClause("  annual   2025_pdf  ")
        assertEquals(
            "_display_name LIKE ? ESCAPE '\\' AND _display_name LIKE ? ESCAPE '\\'",
            multiClause,
        )
        assertEquals(listOf("%annual%", "%2025\\_pdf%"), multiArgs.toList())
    }
}
