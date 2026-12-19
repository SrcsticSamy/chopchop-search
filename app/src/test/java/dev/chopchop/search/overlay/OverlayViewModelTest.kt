package dev.chopchop.search.overlay

import androidx.lifecycle.ViewModelStore
import dev.chopchop.search.data.GestureSensitivity
import dev.chopchop.search.data.GestureType
import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.data.SettingsRepository
import dev.chopchop.search.data.ThemeMode
import dev.chopchop.search.data.UsageStats
import dev.chopchop.search.data.UserSettings
import dev.chopchop.search.search.AppItem
import dev.chopchop.search.search.CatalogSnapshot
import dev.chopchop.search.search.ContactItem
import dev.chopchop.search.search.FileItem
import dev.chopchop.search.search.FileType
import dev.chopchop.search.search.SearchCatalog
import dev.chopchop.search.search.SearchEngine
import dev.chopchop.search.search.SettingItem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Fake implementation of [SearchCatalog] for pure JVM unit tests.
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
    val launchedSettings = mutableListOf<SettingItem>()
    val dialedContacts = mutableListOf<ContactItem>()
    val messagedContacts = mutableListOf<ContactItem>()
    val openedFiles = mutableListOf<FileItem>()
    val deepFiles = mutableListOf<FileItem>()
    var warmUpCount = 0
    var refreshIfNeededCount = 0
    var forceRefreshCount = 0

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

/**
 * Fake implementation of [SettingsRepository] for pure JVM unit tests.
 */
class FakeOverlaySettingsRepository(
    initialSettings: UserSettings = UserSettings(),
    initialAppUsage: Map<String, UsageStats> = emptyMap(),
    initialSettingUsage: Map<String, UsageStats> = emptyMap(),
    initialContactUsage: Map<Long, UsageStats> = emptyMap(),
) : SettingsRepository {
    private val _userSettings = MutableStateFlow(initialSettings)
    override val userSettings: Flow<UserSettings> = _userSettings

    private val _appUsage = MutableStateFlow(initialAppUsage)
    override val appUsage: Flow<Map<String, UsageStats>> = _appUsage

    private val _settingUsage = MutableStateFlow(initialSettingUsage)
    override val settingUsage: Flow<Map<String, UsageStats>> = _settingUsage

    private val _contactUsage = MutableStateFlow(initialContactUsage)
    override val contactUsage: Flow<Map<Long, UsageStats>> = _contactUsage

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

@OptIn(ExperimentalCoroutinesApi::class)
class OverlayViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private lateinit var searchCatalog: FakeSearchCatalog
    private lateinit var settingsRepository: FakeOverlaySettingsRepository
    private lateinit var viewModel: OverlayViewModel

    private val sampleApps =
        listOf(
            AppItem(label = "Camera", packageName = "com.android.camera", className = "CameraActivity"),
            AppItem(label = "Chrome", packageName = "com.android.chrome", className = "MainActivity"),
            AppItem(label = "Chromium", packageName = "org.chromium.chrome", className = "MainActivity"),
            AppItem(label = "Google Chrome", packageName = "com.google.chrome", className = "MainActivity"),
            AppItem(label = "Calculator", packageName = "com.android.calculator2", className = "Calculator"),
            AppItem(label = "Calendar", packageName = "com.google.android.calendar", className = "AllInOneActivity"),
            AppItem(label = "Clock", packageName = "com.google.android.deskclock", className = "DeskClock"),
        )

    private val sampleContacts =
        listOf(
            ContactItem(id = 1L, displayName = "Alice Smith", phoneNumber = "+15551234567"),
            ContactItem(id = 2L, displayName = "Bob Jones", phoneNumber = "+15559876543", nickname = "Bobby"),
            ContactItem(id = 3L, displayName = "Charlie Brown", phoneNumber = "+15555551212"),
        )

    private val sampleFiles =
        listOf(
            FileItem(
                id = 1L,
                displayName = "Resume.pdf",
                path = "/sdcard/Documents/Resume.pdf",
                mimeType = "application/pdf",
                sizeBytes = 250_000L,
                parentDirectory = "Documents",
                fileType = FileType.PDF,
            ),
            FileItem(
                id = 2L,
                displayName = "Report.docx",
                path = "/sdcard/Documents/Report.docx",
                mimeType = "application/msword",
                sizeBytes = 500_000L,
                parentDirectory = "Documents",
                fileType = FileType.DOCUMENT,
            ),
        )

    private val sampleSettings =
        listOf(
            SettingItem(
                id = "settings.wifi",
                title = "Wi-Fi",
                intentAction = "android.settings.WIFI_SETTINGS",
                keywords = listOf("wifi", "wireless", "internet"),
            ),
            SettingItem(
                id = "settings.bluetooth",
                title = "Bluetooth",
                intentAction = "android.settings.BLUETOOTH_SETTINGS",
                keywords = listOf("bluetooth", "bt"),
            ),
            SettingItem(
                id = "settings.display",
                title = "Display",
                intentAction = "android.settings.DISPLAY_SETTINGS",
                keywords = listOf("display", "refresh rate"),
            ),
        )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        searchCatalog =
            FakeSearchCatalog(
                initialApps = sampleApps,
                initialSettings = sampleSettings,
                initialContacts = sampleContacts,
                initialFiles = sampleFiles,
            )
        settingsRepository = FakeOverlaySettingsRepository()
        viewModel =
            OverlayViewModel(
                searchCatalog = searchCatalog,
                settingsRepository = settingsRepository,
                searchDispatcher = testDispatcher,
            )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private var dismissCount = 0

    private fun TestScope.subscribeUiState() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.dismissEvent.collect { dismissCount++ }
        }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }
    }

    @Test
    fun zeroState_emitsUpToFourApps() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("", state.query)
            assertEquals(SearchEngine.MAX_ZERO_STATE_ITEMS, state.zeroStateApps.size)
            assertEquals(4, state.zeroStateApps.size)
            assertTrue(state.searchResults.isEmpty())
            assertTrue(state.contactResults.isEmpty())
            assertTrue(state.fileResults.isEmpty())
            assertNull(state.topHit)
            assertTrue(state.isAppsCategoryEnabled)
            assertTrue(state.isContactsCategoryEnabled)
            assertTrue(state.isFilesCategoryEnabled)
        }

    @Test
    fun zeroState_ranksAppsByUsageAfterTapAndImeGo_andFallsBackToAlphabetical() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            // 1. Initial zero state: no launches recorded. Should fallback to alphabetical order:
            // "Calculator", "Calendar", "Camera", "Chrome"
            val initialState = viewModel.uiState.value
            assertEquals(
                listOf("Calculator", "Calendar", "Camera", "Chrome"),
                initialState.zeroStateApps.map { it.label },
            )

            // 2. Launch "Clock" via onAppClicked (tap)
            val clockApp = sampleApps.first { it.label == "Clock" }
            viewModel.onAction(OverlayAction.AppClicked(clockApp))
            advanceUntilIdle()

            // "Clock" should now have 1 launch and rank 1st in zero state
            val stateAfterClockTap = viewModel.uiState.value
            assertEquals(
                listOf("Clock", "Calculator", "Calendar", "Camera"),
                stateAfterClockTap.zeroStateApps.map { it.label },
            )

            // 3. Launch "Chromium" via IME Go (typing query and triggering IME action)
            viewModel.onAction(OverlayAction.QueryChanged("Chromium"))
            advanceUntilIdle()
            assertEquals(
                "Chromium",
                viewModel.uiState.value.topHit
                    ?.label,
            )

            viewModel.onAction(OverlayAction.ImeGo())
            advanceUntilIdle()

            // Return to zero-state by clearing query
            viewModel.onAction(OverlayAction.ClearQuery)
            advanceUntilIdle()

            // "Clock" and "Chromium" both have 1 launch.
            // Both "Clock" and "Chromium" are in top 2; remaining 2 slots fallback to alphabetical.
            val stateAfterImeGo = viewModel.uiState.value
            val topTwoLabels =
                stateAfterImeGo.zeroStateApps
                    .take(2)
                    .map { it.label }
                    .toSet()
            assertEquals(setOf("Clock", "Chromium"), topTwoLabels)
            assertEquals(
                listOf("Calculator", "Calendar"),
                stateAfterImeGo.zeroStateApps.drop(2).map { it.label },
            )

            // 4. Launch "Clock" again to give it 2 launches:
            viewModel.onAction(OverlayAction.AppClicked(clockApp))
            advanceUntilIdle()

            val stateAfterSecondClock = viewModel.uiState.value
            assertEquals("Clock", stateAfterSecondClock.zeroStateApps.first().label)
            assertEquals("Chromium", stateAfterSecondClock.zeroStateApps[1].label)
            assertEquals("Calculator", stateAfterSecondClock.zeroStateApps[2].label)
            assertEquals("Calendar", stateAfterSecondClock.zeroStateApps[3].label)
        }

    @Test
    fun searchFiltering_prefixMatchesRankAheadOfSubstringMatches_andPopulatesTopHit() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.QueryChanged("chrom"))
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("chrom", state.query)
            assertTrue(state.zeroStateApps.isEmpty())

            // Prefix matches: "Chrome", "Chromium"
            // Substring match: "Google Chrome"
            assertEquals(3, state.searchResults.size)
            assertEquals("Chrome", state.searchResults[0].label)
            assertEquals("Chromium", state.searchResults[1].label)
            assertEquals("Google Chrome", state.searchResults[2].label)

            // Top hit should be the first prefix match
            assertNotNull(state.topHit)
            assertEquals("Chrome", state.topHit?.label)
        }

    @Test
    fun searchFiltering_populatesContactAndFileResults() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.QueryChanged("Alice"))
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(1, state.contactResults.size)
            assertEquals("Alice Smith", state.contactResults[0].displayName)

            viewModel.onAction(OverlayAction.QueryChanged("Resume"))
            advanceUntilIdle()

            val fileState = viewModel.uiState.value
            assertEquals(1, fileState.fileResults.size)
            assertEquals("Resume.pdf", fileState.fileResults[0].displayName)
        }

    @Test
    fun searchFiltering_isUnboundedAndReturnsAllMatches() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            val twelveApps =
                (1..12).map { index ->
                    AppItem(
                        label = "Spotlight App $index",
                        packageName = "com.spotlight.app$index",
                        className = "MainActivity",
                    )
                }
            searchCatalog.setApps(twelveApps)
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.QueryChanged("Spotlight"))
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(12, state.searchResults.size)
        }

    @Test
    fun settingsToggle_disablingAppsCategoryHidesZeroStateAndSearchResults() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            // 1. In zero state, disabling APPS category empties zeroStateApps
            settingsRepository.toggleCategory(SearchCategory.APPS, false)
            advanceUntilIdle()

            var state = viewModel.uiState.value
            assertFalse(state.isAppsCategoryEnabled)
            assertTrue(state.zeroStateApps.isEmpty())
            assertTrue(state.searchResults.isEmpty())

            // 2. In search query state, disabling APPS category suppresses results and topHit
            viewModel.onAction(OverlayAction.QueryChanged("Chrom"))
            advanceUntilIdle()

            state = viewModel.uiState.value
            assertFalse(state.isAppsCategoryEnabled)
            assertTrue(state.searchResults.isEmpty())
            assertNull(state.topHit)

            // 3. Re-enabling APPS category restores results
            settingsRepository.toggleCategory(SearchCategory.APPS, true)
            advanceUntilIdle()

            state = viewModel.uiState.value
            assertTrue(state.isAppsCategoryEnabled)
            assertEquals(3, state.searchResults.size)
            assertEquals("Chrome", state.topHit?.label)
        }

    @Test
    fun settingsToggle_disablingContactsAndFilesIndependentlyHidesSections() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.QueryChanged("Alice"))
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.isContactsCategoryEnabled)
            assertEquals(1, viewModel.uiState.value.contactResults.size)

            // Toggle contacts off
            settingsRepository.toggleCategory(SearchCategory.CONTACTS, false)
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.isContactsCategoryEnabled)
            assertTrue(
                viewModel.uiState.value.contactResults
                    .isEmpty(),
            )

            // Toggle contacts on
            settingsRepository.toggleCategory(SearchCategory.CONTACTS, true)
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.isContactsCategoryEnabled)
            assertEquals(1, viewModel.uiState.value.contactResults.size)

            // Query file
            viewModel.onAction(OverlayAction.QueryChanged("Resume"))
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.isFilesCategoryEnabled)
            assertEquals(1, viewModel.uiState.value.fileResults.size)

            // Toggle files off
            settingsRepository.toggleCategory(SearchCategory.FILES, false)
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.isFilesCategoryEnabled)
            assertTrue(
                viewModel.uiState.value.fileResults
                    .isEmpty(),
            )

            // Toggle files on
            settingsRepository.toggleCategory(SearchCategory.FILES, true)
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.isFilesCategoryEnabled)
            assertEquals(1, viewModel.uiState.value.fileResults.size)
        }

    @Test
    fun onContactDialClicked_invokesDialAndTriggersDismissal() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            val contact = sampleContacts[0]
            viewModel.onAction(OverlayAction.ContactDialClicked(contact))
            advanceUntilIdle()

            assertEquals(1, searchCatalog.dialedContacts.size)
            assertEquals(contact, searchCatalog.dialedContacts[0])
            assertEquals(1, dismissCount)
            val usage = settingsRepository.contactUsage.first()
            assertEquals(1, usage[contact.id]?.launchCount)
        }

    @Test
    fun onContactMessageClicked_invokesMessageAndTriggersDismissal() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            val contact = sampleContacts[0]
            viewModel.onAction(OverlayAction.ContactMessageClicked(contact))
            advanceUntilIdle()

            assertEquals(1, searchCatalog.messagedContacts.size)
            assertEquals(contact, searchCatalog.messagedContacts[0])
            assertEquals(1, dismissCount)
            val usage = settingsRepository.contactUsage.first()
            assertEquals(1, usage[contact.id]?.launchCount)
        }

    @Test
    fun onFileClicked_invokesOpenFileAndTriggersDismissal() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            val file = sampleFiles[0]
            viewModel.onAction(OverlayAction.FileClicked(file))
            advanceUntilIdle()

            assertEquals(1, searchCatalog.openedFiles.size)
            assertEquals(file, searchCatalog.openedFiles[0])
            assertEquals(1, dismissCount)
        }

    @Test
    fun refreshSources_invokesAllRepositories() =
        runTest(testDispatcher) {
            viewModel.refreshSources()
            assertEquals(1, searchCatalog.forceRefreshCount)
        }

    @Test
    fun onImeGoTriggered_launchesTopHitAndTriggersDismissal() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.QueryChanged("chrom"))
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.ImeGo())
            advanceUntilIdle()

            // Verify app was launched
            assertEquals(1, searchCatalog.launchedApps.size)
            assertEquals("Chrome", searchCatalog.launchedApps[0].label)

            // Verify app launch was recorded
            val usage = settingsRepository.appUsage.first()
            assertEquals(1, usage[searchCatalog.launchedApps[0].packageName]?.launchCount)

            // Verify dismissal event was emitted
            assertEquals(1, dismissCount)
        }

    @Test
    fun onImeGoTriggered_withSubstringOnlyMatch_launchesFirstSearchResult() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            // "deskclock" is only contained in packageName/label substring
            viewModel.onAction(OverlayAction.QueryChanged("Google"))
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.ImeGo())
            advanceUntilIdle()

            assertEquals(1, searchCatalog.launchedApps.size)
            assertEquals("Google Chrome", searchCatalog.launchedApps[0].label)
            val usage = settingsRepository.appUsage.first()
            assertEquals(1, usage[searchCatalog.launchedApps[0].packageName]?.launchCount)
            assertEquals(1, dismissCount)
        }

    @Test
    fun onImeGoTriggered_fallsBackToContactWhenNoAppMatches() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.QueryChanged("Alice"))
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.ImeGo())
            advanceUntilIdle()

            assertEquals(0, searchCatalog.launchedApps.size)
            assertEquals(1, searchCatalog.dialedContacts.size)
            assertEquals("Alice Smith", searchCatalog.dialedContacts[0].displayName)
            assertEquals(1, dismissCount)
        }

    @Test
    fun onImeGoTriggered_fallsBackToFileWhenNoAppOrContactMatches() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.QueryChanged("Resume"))
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.ImeGo())
            advanceUntilIdle()

            assertEquals(0, searchCatalog.launchedApps.size)
            assertEquals(0, searchCatalog.dialedContacts.size)
            assertEquals(1, searchCatalog.openedFiles.size)
            assertEquals("Resume.pdf", searchCatalog.openedFiles[0].displayName)
            assertEquals(1, dismissCount)
        }

    @Test
    fun onAppClicked_launchesAppAndTriggersDismissal() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            val targetApp = sampleApps[0]
            viewModel.onAction(OverlayAction.AppClicked(targetApp))
            advanceUntilIdle()

            assertEquals(1, searchCatalog.launchedApps.size)
            assertEquals(targetApp, searchCatalog.launchedApps[0])
            assertEquals(1, dismissCount)
            val usage = settingsRepository.appUsage.first()
            assertEquals(1, usage[targetApp.packageName]?.launchCount)
        }

    @Test
    fun onClearQuery_resetsQueryToBlankAndRestoresZeroState() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.QueryChanged("Chrome"))
            advanceUntilIdle()
            assertEquals("Chrome", viewModel.uiState.value.query)

            viewModel.onAction(OverlayAction.ClearQuery)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("", state.query)
            assertEquals(4, state.zeroStateApps.size)
            assertTrue(state.searchResults.isEmpty())
            assertNull(state.topHit)
        }

    @Test
    fun onLoadMoreFilesClicked_triggersDeepFileSearchAndUpdatesState() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            val deepPdf =
                FileItem(
                    id = 99L,
                    displayName = "DeepArchivedResume.pdf",
                    path = "/sdcard/Archive/DeepArchivedResume.pdf",
                    mimeType = "application/pdf",
                    sizeBytes = 1_000_000L,
                    parentDirectory = "Archive",
                    fileType = FileType.PDF,
                )
            searchCatalog.deepFiles.add(deepPdf)

            viewModel.onAction(OverlayAction.QueryChanged("Resume"))
            advanceUntilIdle()

            assertEquals(1, viewModel.uiState.value.fileResults.size)
            assertFalse(viewModel.uiState.value.hasSearchedMoreFiles)

            viewModel.onAction(OverlayAction.LoadMoreFiles)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertTrue(state.hasSearchedMoreFiles)
            assertFalse(state.isSearchingMoreFiles)
            assertEquals(2, state.fileResults.size)
            assertEquals("Resume.pdf", state.fileResults[0].displayName)
            assertEquals("DeepArchivedResume.pdf", state.fileResults[1].displayName)
        }

    @Test
    fun settingsToggle_disablingSettingsCategoryHidesSettingsResults() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.QueryChanged("wifi"))
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.isSettingsCategoryEnabled)
            assertEquals(1, viewModel.uiState.value.settingResults.size)
            assertEquals(
                "Wi-Fi",
                viewModel.uiState.value.settingResults[0]
                    .title,
            )

            // Toggle Settings off
            settingsRepository.toggleCategory(SearchCategory.SETTINGS, false)
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.isSettingsCategoryEnabled)
            assertTrue(
                viewModel.uiState.value.settingResults
                    .isEmpty(),
            )

            // Toggle Settings on
            settingsRepository.toggleCategory(SearchCategory.SETTINGS, true)
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.isSettingsCategoryEnabled)
            assertEquals(1, viewModel.uiState.value.settingResults.size)
            assertEquals(
                "Wi-Fi",
                viewModel.uiState.value.settingResults[0]
                    .title,
            )
        }

    @Test
    fun onSettingClicked_invokesLaunchSettingAndTriggersDismissal() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            val setting = sampleSettings[0]
            viewModel.onAction(OverlayAction.SettingClicked(setting))
            advanceUntilIdle()

            assertEquals(1, searchCatalog.launchedSettings.size)
            assertEquals(setting, searchCatalog.launchedSettings[0])
            val usage = settingsRepository.settingUsage.first()
            assertEquals(1, usage[setting.id]?.launchCount)
            assertEquals(1, dismissCount)
        }

    @Test
    fun onImeGoTriggered_launchesTopSettingWhenOnlySettingsMatch() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.QueryChanged("refresh rate"))
            advanceUntilIdle()

            assertTrue(
                viewModel.uiState.value.searchResults
                    .isEmpty(),
            )
            assertTrue(
                viewModel.uiState.value.contactResults
                    .isEmpty(),
            )
            assertTrue(
                viewModel.uiState.value.fileResults
                    .isEmpty(),
            )
            assertEquals(1, viewModel.uiState.value.settingResults.size)
            assertEquals(
                "Display",
                viewModel.uiState.value.settingResults[0]
                    .title,
            )

            viewModel.onAction(OverlayAction.ImeGo())
            advanceUntilIdle()

            assertEquals(1, searchCatalog.launchedSettings.size)
            assertEquals("Display", searchCatalog.launchedSettings[0].title)
            val usage = settingsRepository.settingUsage.first()
            assertEquals(1, usage["settings.display"]?.launchCount)
            assertEquals(1, dismissCount)
        }

    @Test
    fun onImeGoTriggered_prioritizesSettingsOverContactsAndFiles() =
        runTest(testDispatcher) {
            searchCatalog.setContacts(
                listOf(ContactItem(id = 10L, displayName = "Wifi Installer", phoneNumber = "+15559998888")),
            )
            searchCatalog.setFiles(
                listOf(
                    FileItem(
                        id = 20L,
                        displayName = "wifi_config.txt",
                        path = "/sdcard/wifi_config.txt",
                        mimeType = "text/plain",
                        sizeBytes = 120L,
                        parentDirectory = "sdcard",
                        fileType = FileType.DOCUMENT,
                    ),
                ),
            )
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.QueryChanged("wifi"))
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertTrue(state.searchResults.isEmpty())
            assertTrue(state.settingResults.isNotEmpty())
            assertTrue(state.contactResults.isNotEmpty())
            assertTrue(state.fileResults.isNotEmpty())

            viewModel.onAction(OverlayAction.ImeGo())
            advanceUntilIdle()

            // Settings is visually above Contacts and Files, so IME Go must launch the Setting
            assertEquals(1, searchCatalog.launchedSettings.size)
            assertEquals("Wi-Fi", searchCatalog.launchedSettings[0].title)
            val usage = settingsRepository.settingUsage.first()
            assertEquals(1, usage["settings.wifi"]?.launchCount)
            assertTrue(searchCatalog.dialedContacts.isEmpty())
            assertTrue(searchCatalog.openedFiles.isEmpty())
            assertEquals(1, dismissCount)
        }

    @Test
    fun categoryPager_initialState_isAppsCategory() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(SearchCategory.APPS, state.selectedCategory)
            assertEquals(0, state.selectedPageIndex)
        }

    @Test
    fun onCategorySelected_manuallySwitchesActiveCategory() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.CategorySelected(SearchCategory.SETTINGS))
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(SearchCategory.SETTINGS, state.selectedCategory)
            assertEquals(1, state.selectedPageIndex)
        }

    @Test
    fun categoryPillCounts_accuratelyReflectLiveMatches() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.QueryChanged("chrom"))
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(state.searchResults.size, state.matchCountFor(SearchCategory.APPS))
            assertEquals(state.settingResults.size, state.matchCountFor(SearchCategory.SETTINGS))
            assertEquals(state.contactResults.size, state.matchCountFor(SearchCategory.CONTACTS))
            assertEquals(state.fileResults.size, state.matchCountFor(SearchCategory.FILES))
            assertEquals(state.searchResults.size, state.categoryCounts[SearchCategory.APPS])
            assertTrue(state.matchCountFor(SearchCategory.APPS) > 0)
        }

    @Test
    fun smartAutoJump_whenAppsEmpty_switchesToHighestScoringMatch() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.QueryChanged("wifi"))
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertTrue(state.searchResults.isEmpty())
            assertTrue(state.settingResults.isNotEmpty())
            assertEquals(SearchCategory.SETTINGS, state.selectedCategory)
            assertEquals(1, state.selectedPageIndex)
        }

    @Test
    fun smartAutoJump_resetsToApps_whenQueryCleared() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.QueryChanged("wifi"))
            advanceUntilIdle()

            var state = viewModel.uiState.value
            assertEquals(SearchCategory.SETTINGS, state.selectedCategory)

            viewModel.onAction(OverlayAction.ClearQuery)
            advanceUntilIdle()

            state = viewModel.uiState.value
            assertEquals(SearchCategory.APPS, state.selectedCategory)
            assertEquals(0, state.selectedPageIndex)
        }

    @Test
    fun onImeGoTriggered_launchesTopHitOfActivePage() =
        runTest(testDispatcher) {
            searchCatalog.setContacts(
                listOf(ContactItem(id = 99L, displayName = "Chrome Support", phoneNumber = "+18005550199")),
            )
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.QueryChanged("chrom"))
            advanceUntilIdle()

            var state = viewModel.uiState.value
            assertTrue(state.searchResults.isNotEmpty())
            assertEquals(SearchCategory.APPS, state.selectedCategory)

            viewModel.onAction(OverlayAction.CategorySelected(SearchCategory.CONTACTS))
            advanceUntilIdle()

            state = viewModel.uiState.value
            assertEquals(SearchCategory.CONTACTS, state.selectedCategory)
            assertNotNull(state.topContact)

            viewModel.onAction(OverlayAction.ImeGo())
            advanceUntilIdle()

            assertEquals(1, searchCatalog.dialedContacts.size)
            assertEquals("Chrome Support", searchCatalog.dialedContacts[0].displayName)
            assertTrue(searchCatalog.launchedApps.isEmpty())
            assertEquals(1, dismissCount)
        }

    @Test
    fun onQueryChanged_whenBlank_resetsUserSelectedCategory() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.CategorySelected(SearchCategory.SETTINGS))
            advanceUntilIdle()
            assertEquals(SearchCategory.SETTINGS, viewModel.uiState.value.selectedCategory)

            viewModel.onAction(OverlayAction.QueryChanged(""))
            advanceUntilIdle()
            assertEquals(SearchCategory.APPS, viewModel.uiState.value.selectedCategory)
            assertEquals(0, viewModel.uiState.value.selectedPageIndex)
        }

    @Test
    fun onImeGoTriggered_withExplicitVisibleCategory_respectsPassedCategory() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.QueryChanged("wifi"))
            advanceUntilIdle()

            val state = viewModel.uiState.value
            // ViewModel auto-jump candidate is SETTINGS
            assertEquals(SearchCategory.SETTINGS, state.selectedCategory)

            // When UI passes APPS (page still visible before UI debounce / animation completes):
            viewModel.onAction(OverlayAction.ImeGo(SearchCategory.APPS))
            advanceUntilIdle()

            // Does not trigger SETTINGS launch
            assertTrue(searchCatalog.launchedSettings.isEmpty())
            assertEquals(0, dismissCount)
        }

    @Test
    fun enabledCategories_whenAppsDisabled_excludesAppsAndComputesRelativePageIndex() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            settingsRepository.toggleCategory(SearchCategory.APPS, false)
            settingsRepository.toggleCategory(SearchCategory.FILES, false)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(listOf(SearchCategory.SETTINGS, SearchCategory.CONTACTS), state.enabledCategories)
            assertEquals(SearchCategory.SETTINGS, state.selectedCategory)
            assertEquals(0, state.selectedPageIndex)

            viewModel.onAction(OverlayAction.CategorySelected(SearchCategory.CONTACTS))
            advanceUntilIdle()
            assertEquals(1, viewModel.uiState.value.selectedPageIndex)
        }

    @Test
    fun enabledCategories_canonicalOrderFallback_whenSetHasNonEnumInsertionOrder() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            // Turn off APPS, SETTINGS, CONTACTS so only FILES remains
            settingsRepository.toggleCategory(SearchCategory.APPS, false)
            settingsRepository.toggleCategory(SearchCategory.SETTINGS, false)
            settingsRepository.toggleCategory(SearchCategory.CONTACTS, false)
            // Re-enable SETTINGS after FILES, so Set insertion order is [FILES, SETTINGS]
            settingsRepository.toggleCategory(SearchCategory.SETTINGS, true)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(listOf(SearchCategory.SETTINGS, SearchCategory.FILES), state.enabledCategories)
            // defaultFallback must follow canonical enum order (SETTINGS before FILES), not Set iteration order
            assertEquals(SearchCategory.SETTINGS, state.selectedCategory)
            assertEquals(0, state.selectedPageIndex)
        }

    @Test
    fun disablingCurrentlyUserSelectedCategory_resetsToEnabledFallback_blankQuery() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.CategorySelected(SearchCategory.CONTACTS))
            advanceUntilIdle()
            assertEquals(SearchCategory.CONTACTS, viewModel.uiState.value.selectedCategory)

            // Disable CONTACTS while user has it selected
            settingsRepository.toggleCategory(SearchCategory.CONTACTS, false)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(SearchCategory.APPS, state.selectedCategory)
            assertEquals(0, state.selectedPageIndex)
            assertFalse(state.isContactsCategoryEnabled)
        }

    @Test
    fun disablingCurrentlyUserSelectedCategory_resetsToAutoJumpOrFallback_nonBlankQuery() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.QueryChanged("wifi"))
            advanceUntilIdle()
            assertEquals(SearchCategory.SETTINGS, viewModel.uiState.value.selectedCategory)

            // User manually overrides to FILES
            viewModel.onAction(OverlayAction.CategorySelected(SearchCategory.FILES))
            advanceUntilIdle()
            assertEquals(SearchCategory.FILES, viewModel.uiState.value.selectedCategory)

            // Disable FILES in settings while query is active
            settingsRepository.toggleCategory(SearchCategory.FILES, false)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            // Falls back to autoJumpCategory (SETTINGS for "wifi") instead of retaining disabled FILES
            assertEquals(SearchCategory.SETTINGS, state.selectedCategory)
            assertFalse(state.isFilesCategoryEnabled)
        }

    @Test
    fun disablingCurrentlyUserSelectedCategory_whenNoAutoJumpMatches_fallsBackToCanonicalFirstEnabled() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            // Disable APPS so SETTINGS is canonical first
            settingsRepository.toggleCategory(SearchCategory.APPS, false)
            viewModel.onAction(OverlayAction.QueryChanged("nonexistentquery"))
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.CategorySelected(SearchCategory.CONTACTS))
            advanceUntilIdle()
            assertEquals(SearchCategory.CONTACTS, viewModel.uiState.value.selectedCategory)

            // Disable CONTACTS: no query matches exist, so it must fall back to canonical first enabled (SETTINGS)
            settingsRepository.toggleCategory(SearchCategory.CONTACTS, false)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(SearchCategory.SETTINGS, state.selectedCategory)
            assertEquals(0, state.selectedPageIndex)
        }

    @Test
    fun zeroState_emitsUpToMaxZeroStateItemsForEachCategory_whenQueryIsBlank() =
        runTest(testDispatcher) {
            val fiveSettings =
                (1..5).map { idx ->
                    SettingItem(
                        id = "setting.$idx",
                        title = "Setting $idx",
                        intentAction = "action.$idx",
                    )
                }
            val fiveContacts =
                (1..5).map { idx ->
                    ContactItem(
                        id = idx.toLong(),
                        displayName = "Contact $idx",
                        phoneNumber = "+10000$idx",
                    )
                }
            val fiveFiles =
                (1..5).map { idx ->
                    FileItem(
                        id = idx.toLong(),
                        displayName = "File $idx.txt",
                        path = "/sdcard/Documents/File$idx.txt",
                        mimeType = "text/plain",
                        sizeBytes = 100L * idx,
                        parentDirectory = "Documents",
                        fileType = FileType.DOCUMENT,
                    )
                }
            searchCatalog.setSettings(fiveSettings)
            searchCatalog.setContacts(fiveContacts)
            searchCatalog.setFiles(fiveFiles)

            subscribeUiState()
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("", state.query)
            assertEquals(SearchEngine.MAX_ZERO_STATE_ITEMS, state.zeroStateSettings.size)
            assertEquals(SearchEngine.MAX_ZERO_STATE_ITEMS, state.zeroStateContacts.size)
            assertEquals(SearchEngine.MAX_ZERO_STATE_ITEMS, state.zeroStateFiles.size)
            assertEquals(fiveSettings.take(SearchEngine.MAX_ZERO_STATE_ITEMS), state.zeroStateSettings)
            assertEquals(fiveContacts.take(SearchEngine.MAX_ZERO_STATE_ITEMS), state.zeroStateContacts)
            assertEquals(fiveFiles.take(SearchEngine.MAX_ZERO_STATE_ITEMS), state.zeroStateFiles)
        }

    @Test
    fun zeroState_disablingCategories_clearsCorrespondingZeroStateLists_whenQueryIsBlank() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            var state = viewModel.uiState.value
            assertTrue(state.zeroStateSettings.isNotEmpty())
            assertTrue(state.zeroStateContacts.isNotEmpty())
            assertTrue(state.zeroStateFiles.isNotEmpty())

            settingsRepository.toggleCategory(SearchCategory.SETTINGS, false)
            advanceUntilIdle()
            state = viewModel.uiState.value
            assertTrue(state.zeroStateSettings.isEmpty())
            assertTrue(state.zeroStateContacts.isNotEmpty())
            assertTrue(state.zeroStateFiles.isNotEmpty())

            settingsRepository.toggleCategory(SearchCategory.CONTACTS, false)
            advanceUntilIdle()
            state = viewModel.uiState.value
            assertTrue(state.zeroStateSettings.isEmpty())
            assertTrue(state.zeroStateContacts.isEmpty())
            assertTrue(state.zeroStateFiles.isNotEmpty())

            settingsRepository.toggleCategory(SearchCategory.FILES, false)
            advanceUntilIdle()
            state = viewModel.uiState.value
            assertTrue(state.zeroStateSettings.isEmpty())
            assertTrue(state.zeroStateContacts.isEmpty())
            assertTrue(state.zeroStateFiles.isEmpty())
        }

    @Test
    fun zeroState_whenQueryIsNonBlank_zeroStateListsAreEmpty() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            val blankState = viewModel.uiState.value
            assertTrue(blankState.zeroStateApps.isNotEmpty())
            assertTrue(blankState.zeroStateSettings.isNotEmpty())
            assertTrue(blankState.zeroStateContacts.isNotEmpty())
            assertTrue(blankState.zeroStateFiles.isNotEmpty())

            viewModel.onAction(OverlayAction.QueryChanged("test"))
            advanceUntilIdle()

            val searchState = viewModel.uiState.value
            assertEquals("test", searchState.query)
            assertTrue(searchState.zeroStateApps.isEmpty())
            assertTrue(searchState.zeroStateSettings.isEmpty())
            assertTrue(searchState.zeroStateContacts.isEmpty())
            assertTrue(searchState.zeroStateFiles.isEmpty())

            viewModel.onAction(OverlayAction.ClearQuery)
            advanceUntilIdle()

            val restoredState = viewModel.uiState.value
            assertTrue(restoredState.zeroStateApps.isNotEmpty())
            assertTrue(restoredState.zeroStateSettings.isNotEmpty())
            assertTrue(restoredState.zeroStateContacts.isNotEmpty())
            assertTrue(restoredState.zeroStateFiles.isNotEmpty())
        }

    @Test
    fun smartAutoJump_debounces250msWhileUpdatingResultsImmediately() =
        runTest(testDispatcher) {
            searchCatalog.setSettings(
                listOf(
                    SettingItem(
                        id = "settings.intermediate",
                        title = "Intermediate",
                        intentAction = "android.settings.INTERMEDIATE",
                    ),
                ),
            )
            searchCatalog.setContacts(
                listOf(
                    ContactItem(
                        id = 20L,
                        displayName = "Media Player",
                        phoneNumber = "+15550003",
                    ),
                ),
            )
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.QueryChanged("inter"))
            advanceUntilIdle()
            assertEquals(SearchCategory.SETTINGS, viewModel.uiState.value.selectedCategory)

            viewModel.onAction(OverlayAction.QueryChanged("media"))
            runCurrent()
            advanceTimeBy(200)
            runCurrent()

            val intermediateState = viewModel.uiState.value
            assertTrue(intermediateState.contactResults.any { it.displayName == "Media Player" })
            assertEquals(SearchCategory.SETTINGS, intermediateState.selectedCategory)
            assertEquals(1, intermediateState.selectedPageIndex)

            advanceTimeBy(60)
            runCurrent()

            val settledState = viewModel.uiState.value
            assertEquals(SearchCategory.CONTACTS, settledState.selectedCategory)
            assertEquals(2, settledState.selectedPageIndex)
        }

    @Test
    fun smartAutoJump_typingNewKeystrokesResets250msDebounceWindow() =
        runTest(testDispatcher) {
            searchCatalog.setSettings(
                listOf(
                    SettingItem(
                        id = "settings.intermediate",
                        title = "Intermediate",
                        intentAction = "android.settings.INTERMEDIATE",
                    ),
                ),
            )
            searchCatalog.setContacts(
                listOf(
                    ContactItem(
                        id = 20L,
                        displayName = "Media Player",
                        phoneNumber = "+15550003",
                    ),
                ),
            )
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.QueryChanged("inter"))
            advanceUntilIdle()
            assertEquals(SearchCategory.SETTINGS, viewModel.uiState.value.selectedCategory)

            viewModel.onAction(OverlayAction.QueryChanged("med"))
            advanceTimeBy(200)
            runCurrent()
            assertEquals(SearchCategory.SETTINGS, viewModel.uiState.value.selectedCategory)

            viewModel.onAction(OverlayAction.QueryChanged("media"))
            advanceTimeBy(200)
            runCurrent()
            assertEquals(SearchCategory.SETTINGS, viewModel.uiState.value.selectedCategory)

            advanceTimeBy(60)
            runCurrent()
            assertEquals(SearchCategory.CONTACTS, viewModel.uiState.value.selectedCategory)
            assertEquals(2, viewModel.uiState.value.selectedPageIndex)
        }

    @Test
    fun smartAutoJump_staysOnNonDefaultCategoryWhileItStillHasMatches_andJumpsBackWhenEmptyOrAppMatches() =
        runTest(testDispatcher) {
            searchCatalog.setContacts(
                listOf(
                    ContactItem(
                        id = 1L,
                        displayName = "Zelda",
                        phoneNumber = "+15550001",
                    ),
                ),
            )
            searchCatalog.setFiles(
                listOf(
                    FileItem(
                        id = 1L,
                        displayName = "Zelda_Save_Data.bin",
                        path = "/sdcard/Zelda_Save_Data.bin",
                        mimeType = "application/octet-stream",
                        sizeBytes = 100L,
                        parentDirectory = "sdcard",
                        fileType = FileType.OTHER,
                    ),
                ),
            )
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.QueryChanged("Zelda_Save"))
            advanceUntilIdle()
            assertEquals(SearchCategory.FILES, viewModel.uiState.value.selectedCategory)

            viewModel.onAction(OverlayAction.QueryChanged("Zelda"))
            advanceUntilIdle()
            assertEquals(1, viewModel.uiState.value.fileResults.size)
            assertEquals(SearchCategory.FILES, viewModel.uiState.value.selectedCategory)

            viewModel.onAction(OverlayAction.QueryChanged("Camera"))
            advanceUntilIdle()
            assertEquals(SearchCategory.APPS, viewModel.uiState.value.selectedCategory)
            assertEquals(0, viewModel.uiState.value.selectedPageIndex)
        }

    @Test
    fun smartAutoJump_typingMedThenMedo_jumpsFromSettingsToContacts() =
        runTest(testDispatcher) {
            searchCatalog.setSettings(
                listOf(
                    SettingItem(
                        id = "settings.media",
                        title = "Media",
                        intentAction = "android.settings.MEDIA_SOUND",
                    ),
                ),
            )
            searchCatalog.setContacts(
                listOf(
                    ContactItem(
                        id = 10L,
                        displayName = "Medo",
                        phoneNumber = "+15550002",
                    ),
                ),
            )
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.QueryChanged("med"))
            advanceUntilIdle()
            assertEquals(SearchCategory.SETTINGS, viewModel.uiState.value.selectedCategory)

            viewModel.onAction(OverlayAction.QueryChanged("medo"))
            advanceUntilIdle()
            assertEquals(SearchCategory.CONTACTS, viewModel.uiState.value.selectedCategory)
        }

    @Test
    fun smartAutoJump_whenCurrentCategoryHasLowerTierMatch_jumpsToSuperiorExactOrPrefixMatch() =
        runTest(testDispatcher) {
            searchCatalog.setSettings(
                listOf(
                    SettingItem(
                        id = "settings.intermediate",
                        title = "Intermediate",
                        intentAction = "android.settings.INTERMEDIATE",
                    ),
                ),
            )
            searchCatalog.setContacts(
                listOf(
                    ContactItem(
                        id = 20L,
                        displayName = "Media Player",
                        phoneNumber = "+15550003",
                    ),
                ),
            )
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.QueryChanged("inter"))
            advanceUntilIdle()
            assertEquals(SearchCategory.SETTINGS, viewModel.uiState.value.selectedCategory)

            viewModel.onAction(OverlayAction.QueryChanged("media"))
            advanceUntilIdle()
            assertEquals(1, viewModel.uiState.value.settingResults.size)
            assertEquals(1, viewModel.uiState.value.contactResults.size)
            assertEquals(SearchCategory.CONTACTS, viewModel.uiState.value.selectedCategory)
        }

    @Test
    fun categorySelection_deadEndRescue_unlocksAndAutoJumpsWhenManualTabBecomesEmpty() =
        runTest(testDispatcher) {
            searchCatalog.setContacts(
                listOf(
                    ContactItem(
                        id = 1L,
                        displayName = "Alice Smith",
                        phoneNumber = "+15551234567",
                    ),
                ),
            )
            searchCatalog.setFiles(
                listOf(
                    FileItem(
                        id = 1L,
                        displayName = "Notes.txt",
                        path = "/sdcard/Notes.txt",
                        mimeType = "text/plain",
                        sizeBytes = 100L,
                        parentDirectory = "sdcard",
                        fileType = FileType.DOCUMENT,
                    ),
                ),
            )
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.CategorySelected(SearchCategory.FILES))
            advanceUntilIdle()
            assertEquals(SearchCategory.FILES, viewModel.uiState.value.selectedCategory)

            viewModel.onAction(OverlayAction.QueryChanged("Notes"))
            advanceUntilIdle()
            assertEquals(1, viewModel.uiState.value.fileResults.size)
            assertEquals(SearchCategory.FILES, viewModel.uiState.value.selectedCategory)

            viewModel.onAction(OverlayAction.QueryChanged("ZzZzZz"))
            advanceUntilIdle()
            assertEquals(0, viewModel.uiState.value.fileResults.size)
            assertEquals(SearchCategory.FILES, viewModel.uiState.value.selectedCategory)

            viewModel.onAction(OverlayAction.QueryChanged("Alice"))
            advanceUntilIdle()
            assertEquals(0, viewModel.uiState.value.fileResults.size)
            assertEquals(1, viewModel.uiState.value.contactResults.size)
            assertEquals(SearchCategory.CONTACTS, viewModel.uiState.value.selectedCategory)

            viewModel.onAction(OverlayAction.QueryChanged("Camera"))
            advanceUntilIdle()
            assertEquals(SearchCategory.APPS, viewModel.uiState.value.selectedCategory)
        }

    @Test
    fun dismissRequested_emitsDismissEvent() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.DismissRequested)
            advanceUntilIdle()

            assertEquals(1, dismissCount)
        }

    @Test
    fun zeroState_ranksSettingsByMostRecentlyUsed_afterSettingClickedAndImeGo() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            // Initial zero state (no usage): catalog order (Wi-Fi, Bluetooth, Display)
            val initialState = viewModel.uiState.value
            assertEquals(
                listOf("Wi-Fi", "Bluetooth", "Display"),
                initialState.zeroStateSettings.map { it.title },
            )

            // 1. Click Display setting
            val displaySetting = sampleSettings.first { it.id == "settings.display" }
            viewModel.onAction(OverlayAction.SettingClicked(displaySetting))
            advanceUntilIdle()

            val settingUsageAfterClick = settingsRepository.settingUsage.first()
            assertEquals(1, settingUsageAfterClick["settings.display"]?.launchCount)

            // Zero-state settings should now rank Display first
            val stateAfterDisplayClick = viewModel.uiState.value
            assertEquals("Display", stateAfterDisplayClick.zeroStateSettings.first().title)

            // 2. Launch Wi-Fi setting via IME Go on SETTINGS category
            viewModel.onAction(OverlayAction.QueryChanged("wifi"))
            advanceUntilIdle()
            assertEquals(SearchCategory.SETTINGS, viewModel.uiState.value.selectedCategory)
            val topSetting = viewModel.uiState.value.topSetting
            assertEquals("Wi-Fi", topSetting?.title)

            viewModel.onAction(OverlayAction.ImeGo())
            advanceUntilIdle()

            val settingUsageAfterImeGo = settingsRepository.settingUsage.first()
            assertEquals(1, settingUsageAfterImeGo["settings.wifi"]?.launchCount)

            // Clear query to inspect zero-state
            viewModel.onAction(OverlayAction.ClearQuery)
            advanceUntilIdle()

            // Most recently used ranks first: Wi-Fi was launched after Display, so Wi-Fi is #1, Display is #2, Bluetooth is #3
            val stateAfterImeGo = viewModel.uiState.value
            assertEquals("Wi-Fi", stateAfterImeGo.zeroStateSettings[0].title)
            assertEquals("Display", stateAfterImeGo.zeroStateSettings[1].title)
            assertEquals("Bluetooth", stateAfterImeGo.zeroStateSettings[2].title)
        }

    @Test
    fun contactActions_dialMessageAndImeGo_recordContactUsage() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            val contact1 = sampleContacts[0]
            val contact2 = sampleContacts[1]
            val contact3 = sampleContacts[2]

            // 1. ContactDialClicked records contact usage
            viewModel.onAction(OverlayAction.ContactDialClicked(contact1))
            advanceUntilIdle()

            var usage = settingsRepository.contactUsage.first()
            assertEquals(1, usage[contact1.id]?.launchCount)
            assertEquals(1, searchCatalog.dialedContacts.size)
            assertEquals(contact1, searchCatalog.dialedContacts[0])

            // 2. ContactMessageClicked records contact usage
            viewModel.onAction(OverlayAction.ContactMessageClicked(contact2))
            advanceUntilIdle()

            usage = settingsRepository.contactUsage.first()
            assertEquals(1, usage[contact2.id]?.launchCount)
            assertEquals(1, searchCatalog.messagedContacts.size)
            assertEquals(contact2, searchCatalog.messagedContacts[0])

            // 3. ImeGo on Contacts page records contact usage
            viewModel.onAction(OverlayAction.CategorySelected(SearchCategory.CONTACTS))
            advanceUntilIdle()
            viewModel.onAction(OverlayAction.QueryChanged("Charlie"))
            advanceUntilIdle()
            assertEquals(SearchCategory.CONTACTS, viewModel.uiState.value.selectedCategory)
            val topContact = viewModel.uiState.value.topContact
            assertEquals("Charlie Brown", topContact?.displayName)

            viewModel.onAction(OverlayAction.ImeGo())
            advanceUntilIdle()

            usage = settingsRepository.contactUsage.first()
            assertEquals(1, usage[contact3.id]?.launchCount)
            assertEquals(2, searchCatalog.dialedContacts.size)
            assertEquals(contact3, searchCatalog.dialedContacts[1])
        }

    @Test
    fun zeroState_contactsShowsFavoritesFirst_andFillsRemainingSlotsWithMostUsed() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            val contacts =
                listOf(
                    ContactItem(id = 1L, displayName = "Alice", phoneNumber = "111", isStarred = false),
                    ContactItem(id = 2L, displayName = "Bob", phoneNumber = "222", isStarred = true),
                    ContactItem(id = 3L, displayName = "Charlie", phoneNumber = "333", isStarred = false),
                    ContactItem(id = 4L, displayName = "David", phoneNumber = "444", isStarred = true),
                    ContactItem(id = 5L, displayName = "Eve", phoneNumber = "555", isStarred = false),
                    ContactItem(id = 6L, displayName = "Frank", phoneNumber = "666", isStarred = false),
                )
            searchCatalog.setContacts(contacts)
            advanceUntilIdle()

            // Record usage for Eve (2 uses) and Charlie (1 use)
            val eve = contacts.first { it.id == 5L }
            val charlie = contacts.first { it.id == 3L }

            viewModel.onAction(OverlayAction.ContactDialClicked(eve))
            advanceUntilIdle()
            viewModel.onAction(OverlayAction.ContactDialClicked(eve))
            advanceUntilIdle()
            viewModel.onAction(OverlayAction.ContactMessageClicked(charlie))
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(SearchEngine.MAX_ZERO_STATE_ITEMS, state.zeroStateContacts.size)
            assertEquals(4, state.zeroStateContacts.size)

            // First two must be the starred favorites (Bob & David)
            val firstTwoNames =
                state.zeroStateContacts
                    .take(2)
                    .map { it.displayName }
                    .toSet()
            assertEquals(setOf("Bob", "David"), firstTwoNames)
            assertTrue(state.zeroStateContacts.take(2).all { it.isStarred })

            // Next two must be the most used non-starred contacts (Eve with 2 uses, Charlie with 1 use)
            assertEquals(listOf("Eve", "Charlie"), state.zeroStateContacts.drop(2).map { it.displayName })
            assertFalse(state.zeroStateContacts[2].isStarred)
            assertFalse(state.zeroStateContacts[3].isStarred)
        }

    @Test
    fun searchPlaceholders_containsExpectedWittyPhrasesWithoutCategoryNames() {
        assertEquals(7, SEARCH_PLACEHOLDERS.size)
        assertTrue(SEARCH_PLACEHOLDERS.all { it.isNotBlank() })
        val forbiddenCategoryTerms = listOf("apps", "settings", "contacts", "files")
        SEARCH_PLACEHOLDERS.forEach { phrase ->
            forbiddenCategoryTerms.forEach { category ->
                assertFalse(
                    "Placeholder '$phrase' should not contain category '$category'",
                    phrase.lowercase().contains(category),
                )
            }
        }
        val expected =
            listOf(
                "What are we looking for?",
                "Where to?",
                "Type a letter, any letter...",
                "You rang?",
                "What's the move?",
                "Say the word...",
                "Looking for something?",
            )
        assertEquals(expected, SEARCH_PLACEHOLDERS)
    }

    @Test
    fun recentSwitcherApps_reflectsRecentPackagesWhenAvailable_excludingFrequentApps() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            // sampleApps zeroStateApps without usage has Calculator, Calendar, Camera, Chrome
            // Pass Camera (in frequent) and Chromium + Clock (not in frequent)
            searchCatalog.setRecentPackages(
                listOf("com.android.camera", "org.chromium.chrome", "com.google.android.deskclock"),
            )
            advanceUntilIdle()

            val state = viewModel.uiState.value
            // Camera is excluded because it is in Frequent (zeroStateApps)
            assertEquals(2, state.recentSwitcherApps.size)
            assertEquals("Chromium", state.recentSwitcherApps[0].label)
            assertEquals("Clock", state.recentSwitcherApps[1].label)
        }

    @Test
    fun recentSwitcherApps_fallsBackToAppUsageRecencyWhenRecentPackagesIsEmpty_excludingFrequentApps() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            val calculatorApp = sampleApps.first { it.label == "Calculator" }
            val calendarApp = sampleApps.first { it.label == "Calendar" }
            val cameraApp = sampleApps.first { it.label == "Camera" }
            val chromeApp = sampleApps.first { it.label == "Chrome" }
            val clockApp = sampleApps.first { it.label == "Clock" }
            val chromiumApp = sampleApps.first { it.label == "Chromium" }

            // Launch 4 apps twice so they become the top 4 in zeroStateApps (Frequent)
            repeat(2) {
                viewModel.onAction(OverlayAction.AppClicked(calculatorApp))
                viewModel.onAction(OverlayAction.AppClicked(calendarApp))
                viewModel.onAction(OverlayAction.AppClicked(cameraApp))
                viewModel.onAction(OverlayAction.AppClicked(chromeApp))
            }
            advanceUntilIdle()

            // Launch Clock and Chromium once so they are in appUsage recency but not Frequent
            viewModel.onAction(OverlayAction.AppClicked(clockApp))
            advanceUntilIdle()
            viewModel.onAction(OverlayAction.AppClicked(chromiumApp))
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(2, state.recentSwitcherApps.size)
            assertEquals("Chromium", state.recentSwitcherApps[0].label)
            assertEquals("Clock", state.recentSwitcherApps[1].label)
            // Verify top 4 zeroStateApps are the 4 frequent apps
            assertEquals(
                listOf("Chrome", "Camera", "Calendar", "Calculator"),
                state.zeroStateApps.map { it.label },
            )
        }

    @Test
    fun onImeGoTriggered_beforeAutoJumpDebounceElapses_dispatchesTargetCategory() =
        runTest(testDispatcher) {
            searchCatalog.setSettings(
                listOf(
                    SettingItem(
                        id = "settings.intermediate",
                        title = "Intermediate",
                        intentAction = "android.settings.INTERMEDIATE",
                    ),
                ),
            )
            searchCatalog.setContacts(
                listOf(
                    ContactItem(
                        id = 20L,
                        displayName = "Media Player",
                        phoneNumber = "+15550003",
                    ),
                ),
            )
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.QueryChanged("inter"))
            advanceUntilIdle()
            assertEquals(SearchCategory.SETTINGS, viewModel.uiState.value.selectedCategory)

            viewModel.onAction(OverlayAction.QueryChanged("media"))
            runCurrent()

            assertEquals(SearchCategory.SETTINGS, viewModel.uiState.value.selectedCategory)

            viewModel.onAction(OverlayAction.ImeGo())
            advanceUntilIdle()

            assertEquals(1, searchCatalog.dialedContacts.size)
            assertEquals("Media Player", searchCatalog.dialedContacts.first().displayName)
            assertEquals(1, dismissCount)
        }

    @Test
    fun onClearQuery_resetsQueryCategoryLockAndDeepFileSearchState() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            val deepPdf =
                FileItem(
                    id = 99L,
                    displayName = "DeepArchivedResume.pdf",
                    path = "/sdcard/Archive/DeepArchivedResume.pdf",
                    mimeType = "application/pdf",
                    sizeBytes = 120_000L,
                    parentDirectory = "Archive",
                    fileType = FileType.PDF,
                )
            searchCatalog.deepFiles.add(deepPdf)

            viewModel.onAction(OverlayAction.QueryChanged("Resume"))
            advanceUntilIdle()
            viewModel.onAction(OverlayAction.LoadMoreFiles)
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.CategorySelected(SearchCategory.FILES))
            advanceUntilIdle()

            val searchState = viewModel.uiState.value
            assertTrue(searchState.hasSearchedMoreFiles)
            assertEquals(SearchCategory.FILES, searchState.selectedCategory)
            assertEquals(3, searchState.selectedPageIndex)
            assertEquals(1, searchState.deepFileMatchCount)

            viewModel.onAction(OverlayAction.ClearQuery)
            advanceUntilIdle()

            val clearedState = viewModel.uiState.value
            assertTrue(clearedState.query.isEmpty())
            assertEquals(SearchCategory.APPS, clearedState.selectedCategory)
            assertEquals(0, clearedState.selectedPageIndex)
            assertFalse(clearedState.hasSearchedMoreFiles)
            assertFalse(clearedState.isSearchingMoreFiles)
            assertEquals(0, clearedState.deepFileMatchCount)
        }

    @Test
    fun usageTelemetry_withInjectedTelemetryScope_persistsEvenWhenViewModelScopeCancelled() =
        runTest(testDispatcher) {
            val telemetryScope = CoroutineScope(SupervisorJob() + testDispatcher)
            val gate = CompletableDeferred<Unit>()
            var recordAppLaunchCalled = false
            val slowSettings =
                object : SettingsRepository by settingsRepository {
                    override suspend fun recordAppLaunch(
                        packageName: String,
                        timestamp: Long,
                    ) {
                        gate.await()
                        settingsRepository.recordAppLaunch(packageName, timestamp)
                        recordAppLaunchCalled = true
                    }
                }

            val store = ViewModelStore()
            val testVm =
                OverlayViewModel(
                    searchCatalog = searchCatalog,
                    settingsRepository = slowSettings,
                    searchDispatcher = testDispatcher,
                    telemetryScope = telemetryScope,
                )
            store.put("testVm", testVm)

            testVm.onAction(OverlayAction.AppClicked(sampleApps.first()))
            runCurrent()
            assertFalse(recordAppLaunchCalled)

            store.clear()
            gate.complete(Unit)
            advanceUntilIdle()

            assertTrue(recordAppLaunchCalled)
            telemetryScope.cancel()
        }

    @Test
    fun categoryLock_temporarilyJumpsAwayWhenEmpty_andRestoresWhenResultsReturn() =
        runTest(testDispatcher) {
            searchCatalog.setContacts(
                listOf(
                    ContactItem(
                        id = 1L,
                        displayName = "Alice Smith",
                        phoneNumber = "+15551234567",
                    ),
                ),
            )
            searchCatalog.setFiles(
                listOf(
                    FileItem(
                        id = 1L,
                        displayName = "Notes.txt",
                        path = "/sdcard/Notes.txt",
                        mimeType = "text/plain",
                        sizeBytes = 100L,
                        parentDirectory = "sdcard",
                        fileType = FileType.DOCUMENT,
                    ),
                ),
            )
            subscribeUiState()
            advanceUntilIdle()

            // 1. Manually lock FILES tab
            viewModel.onAction(OverlayAction.CategorySelected(SearchCategory.FILES))
            advanceUntilIdle()
            assertEquals(SearchCategory.FILES, viewModel.uiState.value.selectedCategory)

            // 2. Query "Notes" matches FILES -> stays on FILES
            viewModel.onAction(OverlayAction.QueryChanged("Notes"))
            advanceUntilIdle()
            assertEquals(1, viewModel.uiState.value.fileResults.size)
            assertEquals(SearchCategory.FILES, viewModel.uiState.value.selectedCategory)

            // 3. User types "Alice": FILES has 0 matches, CONTACTS has 1 match -> temporarily jumps to CONTACTS (0ms)
            viewModel.onAction(OverlayAction.QueryChanged("Alice"))
            runCurrent()
            assertEquals(0, viewModel.uiState.value.fileResults.size)
            assertEquals(1, viewModel.uiState.value.contactResults.size)
            assertEquals(SearchCategory.CONTACTS, viewModel.uiState.value.selectedCategory)

            // 4. Backspace/restore to "Notes": locked FILES category restored immediately (0ms delay)
            viewModel.onAction(OverlayAction.QueryChanged("Notes"))
            runCurrent()
            assertEquals(1, viewModel.uiState.value.fileResults.size)
            assertEquals(SearchCategory.FILES, viewModel.uiState.value.selectedCategory)
        }

    @Test
    fun autoJump_happensImmediatelyWhenActiveCategoryEmpty_andDebouncesWhenActiveCategoryHasMatches() =
        runTest(testDispatcher) {
            searchCatalog.setSettings(
                listOf(
                    SettingItem(
                        id = "settings.wifi",
                        title = "Wi-Fi",
                        intentAction = "android.settings.WIFI_SETTINGS",
                    ),
                    SettingItem(
                        id = "settings.intermediate",
                        title = "Intermediate",
                        intentAction = "android.settings.INTERMEDIATE",
                    ),
                ),
            )
            searchCatalog.setContacts(
                listOf(
                    ContactItem(
                        id = 20L,
                        displayName = "Media Player",
                        phoneNumber = "+15550003",
                    ),
                ),
            )
            subscribeUiState()
            advanceUntilIdle()

            // Part A: Active category (APPS) has 0 matches for "wifi" -> jumps to SETTINGS immediately (0ms)
            viewModel.onAction(OverlayAction.QueryChanged("wifi"))
            runCurrent()
            assertEquals(SearchCategory.SETTINGS, viewModel.uiState.value.selectedCategory)

            // Part B: Active category SETTINGS has matches for "media" (Intermediate, substring tier 3).
            // Target category CONTACTS has superior match (Media Player, prefix tier 1).
            // Active category SETTINGS has 1 match (currentCount > 0), so it must wait 250ms!
            viewModel.onAction(OverlayAction.QueryChanged("media"))
            runCurrent()
            assertEquals(SearchCategory.SETTINGS, viewModel.uiState.value.selectedCategory)
            assertEquals(1, viewModel.uiState.value.settingResults.size)

            // Advance by 200ms -> still on SETTINGS
            advanceTimeBy(200)
            runCurrent()
            assertEquals(SearchCategory.SETTINGS, viewModel.uiState.value.selectedCategory)

            // Advance past 250ms (+60ms -> 260ms total) -> settles to CONTACTS
            advanceTimeBy(60)
            runCurrent()
            assertEquals(SearchCategory.CONTACTS, viewModel.uiState.value.selectedCategory)
        }

    @Test
    fun imeGo_withBlankQuery_launchesZeroStateAppAndRecordsTelemetry_andDoesNotDialContacts() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertTrue(state.query.isBlank())
            val firstZeroApp = state.zeroStateApps.first()

            // 1. ImeGo on APPS tab launches first zero-state app and records telemetry
            viewModel.onAction(OverlayAction.ImeGo())
            advanceUntilIdle()

            assertEquals(1, searchCatalog.launchedApps.size)
            assertEquals(firstZeroApp, searchCatalog.launchedApps.first())
            val appUsage = settingsRepository.appUsage.first()
            assertEquals(1, appUsage[firstZeroApp.packageName]?.launchCount)
            assertEquals(1, dismissCount)

            // 2. Select CONTACTS tab in zero-state; ImeGo does nothing (does not auto-dial)
            viewModel.onAction(OverlayAction.CategorySelected(SearchCategory.CONTACTS))
            advanceUntilIdle()
            assertEquals(SearchCategory.CONTACTS, viewModel.uiState.value.selectedCategory)

            val initialDialCount = searchCatalog.dialedContacts.size
            val initialDismissCount = dismissCount

            viewModel.onAction(OverlayAction.ImeGo())
            advanceUntilIdle()

            assertEquals(initialDialCount, searchCatalog.dialedContacts.size)
            assertEquals(initialDismissCount, dismissCount)
        }

    @Test
    fun loadMoreFiles_duplicateWhileSearchingIsIgnored_andExceptionSetsHasSearchedMoreFilesWithZeroDeepCount() =
        runTest(testDispatcher) {
            var searchMoreFilesCallCount = 0
            val searchGate = CompletableDeferred<List<FileItem>>()

            val slowSearchCatalog =
                object : SearchCatalog by searchCatalog {
                    override suspend fun searchMoreFiles(
                        query: String,
                        maxResults: Int,
                    ): List<FileItem> {
                        searchMoreFilesCallCount++
                        return searchGate.await()
                    }
                }

            val testVm =
                OverlayViewModel(
                    searchCatalog = slowSearchCatalog,
                    settingsRepository = settingsRepository,
                    searchDispatcher = testDispatcher,
                )

            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                testVm.uiState.collect()
            }
            advanceUntilIdle()

            testVm.onAction(OverlayAction.QueryChanged("Resume"))
            advanceUntilIdle()

            // 1. First LoadMoreFiles triggers search and sets isSearching = true
            testVm.onAction(OverlayAction.LoadMoreFiles)
            runCurrent()
            assertEquals(1, searchMoreFilesCallCount)
            assertTrue(testVm.uiState.value.isSearchingMoreFiles)

            // 2. Duplicate LoadMoreFiles while isSearching is ignored
            testVm.onAction(OverlayAction.LoadMoreFiles)
            runCurrent()
            assertEquals(1, searchMoreFilesCallCount)

            // 3. Exception in searchMoreFiles clears isSearching, sets hasSearchedMoreFiles = true
            // and deepFileMatchCount = 0
            searchGate.completeExceptionally(RuntimeException("Disk error"))
            advanceUntilIdle()

            val state = testVm.uiState.value
            assertFalse(state.isSearchingMoreFiles)
            assertTrue(state.hasSearchedMoreFiles)
            assertEquals(0, state.deepFileMatchCount)
        }

    @Test
    fun onImeGoTriggered_whenQueryMatchesAppsAndSettings_andSettingsSelected_launchesSettingsMatchNotApp() =
        runTest(testDispatcher) {
            val dnsApp =
                AppItem(
                    label = "DNS Changer",
                    packageName = "com.example.dns",
                    className = "MainActivity",
                )
            val dnsSetting =
                SettingItem(
                    id = "settings.dns",
                    title = "Private DNS",
                    intentAction = "android.settings.PRIVATE_DNS",
                )
            searchCatalog.setApps(sampleApps + dnsApp)
            searchCatalog.setSettings(sampleSettings + dnsSetting)

            subscribeUiState()
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.QueryChanged("dns"))
            advanceUntilIdle()

            val stateBeforeScroll = viewModel.uiState.value
            assertTrue(stateBeforeScroll.searchResults.any { it.label == "DNS Changer" })
            assertTrue(stateBeforeScroll.settingResults.any { it.title == "Private DNS" })
            assertEquals(SearchCategory.APPS, stateBeforeScroll.selectedCategory)

            // User scrolls / selects Settings category
            viewModel.onAction(OverlayAction.CategorySelected(SearchCategory.SETTINGS))
            advanceUntilIdle()
            assertEquals(SearchCategory.SETTINGS, viewModel.uiState.value.selectedCategory)

            // User presses Enter (ImeGo)
            viewModel.onAction(OverlayAction.ImeGo())
            advanceUntilIdle()

            assertEquals(0, searchCatalog.launchedApps.size)
            assertEquals(1, searchCatalog.launchedSettings.size)
            assertEquals("Private DNS", searchCatalog.launchedSettings.first().title)
            assertEquals(1, dismissCount)
        }

    @Test
    fun onImeGoTriggered_whenQueryMatchesAppsAndSettings_andVisibleCategoryIsSettings_launchesSettingsMatchNotApp() =
        runTest(testDispatcher) {
            val dnsApp =
                AppItem(
                    label = "DNS Changer",
                    packageName = "com.example.dns",
                    className = "MainActivity",
                )
            val dnsSetting =
                SettingItem(
                    id = "settings.dns",
                    title = "Private DNS",
                    intentAction = "android.settings.PRIVATE_DNS",
                )
            searchCatalog.setApps(sampleApps + dnsApp)
            searchCatalog.setSettings(sampleSettings + dnsSetting)

            subscribeUiState()
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.QueryChanged("dns"))
            advanceUntilIdle()

            // Pass settled / visible category from pager to ImeGo
            viewModel.onAction(OverlayAction.ImeGo(visibleCategory = SearchCategory.SETTINGS))
            advanceUntilIdle()

            assertEquals(0, searchCatalog.launchedApps.size)
            assertEquals(1, searchCatalog.launchedSettings.size)
            assertEquals("Private DNS", searchCatalog.launchedSettings.first().title)
            assertEquals(1, dismissCount)
        }

    @Test
    fun onImeGoTriggered_whenQueryMatchesAppsAndSettings_andOnDefaultAppsTab_launchesAppMatch() =
        runTest(testDispatcher) {
            val dnsApp =
                AppItem(
                    label = "DNS Changer",
                    packageName = "com.example.dns",
                    className = "MainActivity",
                )
            val dnsSetting =
                SettingItem(
                    id = "settings.dns",
                    title = "Private DNS",
                    intentAction = "android.settings.PRIVATE_DNS",
                )
            searchCatalog.setApps(sampleApps + dnsApp)
            searchCatalog.setSettings(sampleSettings + dnsSetting)

            subscribeUiState()
            advanceUntilIdle()

            viewModel.onAction(OverlayAction.QueryChanged("dns"))
            advanceUntilIdle()

            // User presses Enter on default APPS tab
            viewModel.onAction(OverlayAction.ImeGo())
            advanceUntilIdle()

            assertEquals(1, searchCatalog.launchedApps.size)
            assertEquals("DNS Changer", searchCatalog.launchedApps.first().label)
            assertEquals(0, searchCatalog.launchedSettings.size)
            assertEquals(1, dismissCount)
        }

    @Test
    fun searchQuery_hidesAppsInHiddenApps_andSurfacesWhenUnhidden() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            // Verify Chrome is in zero-state apps before hiding
            val initialZeroState = viewModel.uiState.value
            assertTrue(initialZeroState.zeroStateApps.any { it.label == "Chrome" })

            // Hide Chrome
            settingsRepository.setAppHidden("com.android.chrome", true)
            advanceUntilIdle()

            val zeroStateAfterHide = viewModel.uiState.value
            assertFalse(zeroStateAfterHide.zeroStateApps.any { it.label == "Chrome" })

            // Query "Chrome" should not return Chrome
            viewModel.onAction(OverlayAction.QueryChanged("Chrome"))
            advanceUntilIdle()
            val stateAfterHide = viewModel.uiState.value
            assertFalse(stateAfterHide.searchResults.any { it.label == "Chrome" })

            // Unhide Chrome
            settingsRepository.setAppHidden("com.android.chrome", false)
            advanceUntilIdle()

            val stateAfterUnhide = viewModel.uiState.value
            assertTrue(stateAfterUnhide.searchResults.any { it.label == "Chrome" })

            // Clear query and verify Chrome is back in zero-state
            viewModel.onAction(OverlayAction.QueryChanged(""))
            advanceUntilIdle()
            val finalZeroState = viewModel.uiState.value
            assertTrue(finalZeroState.zeroStateApps.any { it.label == "Chrome" })
        }

    @Test
    fun loadMoreFiles_queryChangedMidSearch_cancelsInFlightSearchAndAllowsNewSearchWithoutLockup() =
        runTest(testDispatcher) {
            val firstGate = CompletableDeferred<List<FileItem>>()
            val secondGate = CompletableDeferred<List<FileItem>>()
            val requestedQueries = mutableListOf<String>()

            val slowCatalog =
                object : SearchCatalog by searchCatalog {
                    override suspend fun searchMoreFiles(
                        query: String,
                        maxResults: Int,
                    ): List<FileItem> {
                        requestedQueries.add(query)
                        return if (requestedQueries.size == 1) firstGate.await() else secondGate.await()
                    }
                }

            val testVm =
                OverlayViewModel(
                    searchCatalog = slowCatalog,
                    settingsRepository = settingsRepository,
                    searchDispatcher = testDispatcher,
                )
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                testVm.uiState.collect()
            }
            advanceUntilIdle()

            testVm.onAction(OverlayAction.QueryChanged("Resume"))
            advanceUntilIdle()

            testVm.onAction(OverlayAction.LoadMoreFiles)
            runCurrent()
            assertTrue(testVm.uiState.value.isSearchingMoreFiles)
            assertEquals(listOf("Resume"), requestedQueries)

            // Change query mid-search -> cancels first search and resets isSearchingMoreFiles immediately
            testVm.onAction(OverlayAction.QueryChanged("Report"))
            advanceUntilIdle()
            assertFalse(testVm.uiState.value.isSearchingMoreFiles)
            assertFalse(testVm.uiState.value.hasSearchedMoreFiles)

            // Trigger LoadMoreFiles on the new query -> must NOT be locked out
            testVm.onAction(OverlayAction.LoadMoreFiles)
            runCurrent()
            assertTrue(testVm.uiState.value.isSearchingMoreFiles)
            assertEquals(listOf("Resume", "Report"), requestedQueries)

            val deepReport =
                FileItem(
                    id = 55L,
                    displayName = "DeepReport.docx",
                    path = "/sdcard/Archive/DeepReport.docx",
                    mimeType = "application/msword",
                    sizeBytes = 200L,
                    parentDirectory = "Archive",
                    fileType = FileType.DOCUMENT,
                )
            secondGate.complete(listOf(deepReport))
            advanceUntilIdle()

            val settled = testVm.uiState.value
            assertFalse(settled.isSearchingMoreFiles)
            assertTrue(settled.hasSearchedMoreFiles)
            assertEquals(1, settled.deepFileMatchCount)
            assertTrue(settled.fileResults.any { it.displayName == "DeepReport.docx" })
        }

    @Test
    fun clickActions_whenCatalogLaunchFails_doNotDismissOrRecordUsage() =
        runTest(testDispatcher) {
            val failingCatalog =
                object : SearchCatalog by searchCatalog {
                    override fun launchApp(app: AppItem): Boolean = false

                    override fun launchSetting(setting: SettingItem): Boolean = false

                    override fun dialContact(contact: ContactItem): Boolean = false

                    override fun messageContact(contact: ContactItem): Boolean = false

                    override fun openFile(file: FileItem): Boolean = false
                }
            var localDismissCount = 0
            val testVm =
                OverlayViewModel(
                    searchCatalog = failingCatalog,
                    settingsRepository = settingsRepository,
                    searchDispatcher = testDispatcher,
                )
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                testVm.dismissEvent.collect { localDismissCount++ }
            }
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                testVm.uiState.collect()
            }
            advanceUntilIdle()

            testVm.onAction(OverlayAction.AppClicked(sampleApps.first()))
            testVm.onAction(OverlayAction.ContactDialClicked(sampleContacts.first()))
            testVm.onAction(OverlayAction.ContactMessageClicked(sampleContacts.first()))
            testVm.onAction(OverlayAction.FileClicked(sampleFiles.first()))
            testVm.onAction(OverlayAction.SettingClicked(sampleSettings.first()))
            advanceUntilIdle()

            assertEquals(0, localDismissCount)
            assertTrue(settingsRepository.appUsage.first().isEmpty())
            assertTrue(settingsRepository.contactUsage.first().isEmpty())
            assertTrue(settingsRepository.settingUsage.first().isEmpty())
        }

    @Test
    fun autoJump_withZeroDelay_jumpsImmediatelyWithoutWaiting() =
        runTest(testDispatcher) {
            searchCatalog.setSettings(
                listOf(
                    SettingItem(
                        id = "settings.intermediate",
                        title = "Intermediate",
                        intentAction = "android.settings.INTERMEDIATE",
                    ),
                ),
            )
            searchCatalog.setContacts(
                listOf(
                    ContactItem(
                        id = 20L,
                        displayName = "Media Player",
                        phoneNumber = "+15550003",
                    ),
                ),
            )
            val immediateVm =
                OverlayViewModel(
                    searchCatalog = searchCatalog,
                    settingsRepository = settingsRepository,
                    searchDispatcher = testDispatcher,
                    autoJumpDelayMs = 0L,
                )
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                immediateVm.uiState.collect()
            }
            advanceUntilIdle()

            immediateVm.onAction(OverlayAction.QueryChanged("inter"))
            runCurrent()
            assertEquals(SearchCategory.SETTINGS, immediateVm.uiState.value.selectedCategory)

            immediateVm.onAction(OverlayAction.QueryChanged("media"))
            runCurrent()
            assertEquals(SearchCategory.CONTACTS, immediateVm.uiState.value.selectedCategory)
        }
}
