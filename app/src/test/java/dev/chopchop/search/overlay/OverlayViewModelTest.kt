package dev.chopchop.search.overlay

import dev.chopchop.search.data.GestureSensitivity
import dev.chopchop.search.data.GestureType
import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.data.SettingsRepository
import dev.chopchop.search.data.ThemeMode
import dev.chopchop.search.data.UserSettings
import dev.chopchop.search.search.AppItem
import dev.chopchop.search.search.AppRepository
import dev.chopchop.search.search.SearchConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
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
 * Fake implementation of [AppRepository] for pure JVM unit tests.
 */
class FakeAppRepository(
    initialApps: List<AppItem> = emptyList(),
) : AppRepository {
    private val _installedApps = MutableStateFlow(initialApps)
    override val installedApps: StateFlow<List<AppItem>> = _installedApps.asStateFlow()

    val launchedApps = mutableListOf<AppItem>()
    var refreshCount = 0

    fun setApps(apps: List<AppItem>) {
        _installedApps.value = apps
    }

    override fun launchApp(appItem: AppItem): Boolean {
        launchedApps.add(appItem)
        return true
    }

    override fun refreshApps() {
        refreshCount++
    }
}

/**
 * Fake implementation of [SettingsRepository] for pure JVM unit tests.
 */
class FakeOverlaySettingsRepository(
    initialSettings: UserSettings = UserSettings(),
) : SettingsRepository {
    private val _userSettings = MutableStateFlow(initialSettings)
    override val userSettings: Flow<UserSettings> = _userSettings.asStateFlow()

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
}

@OptIn(ExperimentalCoroutinesApi::class)
class OverlayViewModelTest {
    private val testDispatcher = StandardTestDispatcher()
    private lateinit var appRepository: FakeAppRepository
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

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        appRepository = FakeAppRepository(sampleApps)
        settingsRepository = FakeOverlaySettingsRepository()
        viewModel = OverlayViewModel(appRepository, settingsRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.subscribeUiState() {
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
            assertEquals(SearchConstants.MAX_ZERO_STATE_APPS, state.zeroStateApps.size)
            assertEquals(4, state.zeroStateApps.size)
            assertTrue(state.searchResults.isEmpty())
            assertNull(state.topHit)
            assertTrue(state.isAppsCategoryEnabled)
        }

    @Test
    fun searchFiltering_prefixMatchesRankAheadOfSubstringMatches_andPopulatesTopHit() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onQueryChanged("chrom")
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
    fun searchFiltering_resultCapMaxEightEnforced() =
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
            appRepository.setApps(twelveApps)
            advanceUntilIdle()

            viewModel.onQueryChanged("Spotlight")
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(SearchConstants.MAX_SEARCH_APPS, state.searchResults.size)
            assertEquals(8, state.searchResults.size)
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
            viewModel.onQueryChanged("Chrom")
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
    fun onImeGoTriggered_launchesTopHitAndTriggersDismissal() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onQueryChanged("chrom")
            advanceUntilIdle()

            viewModel.onImeGoTriggered()
            advanceUntilIdle()

            // Verify app was launched
            assertEquals(1, appRepository.launchedApps.size)
            assertEquals("Chrome", appRepository.launchedApps[0].label)

            // Verify dismissal event was emitted
            assertEquals(1, viewModel.dismissEvent.replayCache.size)
        }

    @Test
    fun onImeGoTriggered_withSubstringOnlyMatch_launchesFirstSearchResult() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            // "deskclock" is only contained in packageName/label substring
            viewModel.onQueryChanged("Google")
            advanceUntilIdle()

            viewModel.onImeGoTriggered()
            advanceUntilIdle()

            assertEquals(1, appRepository.launchedApps.size)
            assertEquals("Google Chrome", appRepository.launchedApps[0].label)
            assertEquals(1, viewModel.dismissEvent.replayCache.size)
        }

    @Test
    fun onAppClicked_launchesAppAndTriggersDismissal() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            val targetApp = sampleApps[0]
            viewModel.onAppClicked(targetApp)
            advanceUntilIdle()

            assertEquals(1, appRepository.launchedApps.size)
            assertEquals(targetApp, appRepository.launchedApps[0])
            assertEquals(1, viewModel.dismissEvent.replayCache.size)
        }

    @Test
    fun onClearQuery_resetsQueryToBlankAndRestoresZeroState() =
        runTest(testDispatcher) {
            subscribeUiState()
            advanceUntilIdle()

            viewModel.onQueryChanged("Chrome")
            advanceUntilIdle()
            assertEquals("Chrome", viewModel.uiState.value.query)

            viewModel.onClearQuery()
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals("", state.query)
            assertEquals(4, state.zeroStateApps.size)
            assertTrue(state.searchResults.isEmpty())
            assertNull(state.topHit)
        }
}
