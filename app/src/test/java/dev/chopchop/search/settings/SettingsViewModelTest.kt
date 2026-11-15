package dev.chopchop.search.settings

import dev.chopchop.search.data.GestureSensitivity
import dev.chopchop.search.data.GestureType
import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.data.SettingsRepository
import dev.chopchop.search.data.ThemeMode
import dev.chopchop.search.data.UserSettings
import dev.chopchop.search.diagnostics.DiagnosticsLogger
import dev.chopchop.search.gesture.CallAudioState
import dev.chopchop.search.gesture.MotionHardwareAdapter
import dev.chopchop.search.gesture.MotionSession
import dev.chopchop.search.gesture.SensorSubscriptionState
import dev.chopchop.search.onboarding.DeviceReadinessReader
import dev.chopchop.search.onboarding.OemBrand
import dev.chopchop.search.onboarding.OnboardingAction
import dev.chopchop.search.onboarding.PermissionStatus
import dev.chopchop.search.search.AppItem
import dev.chopchop.search.search.CatalogSnapshot
import dev.chopchop.search.search.ContactItem
import dev.chopchop.search.search.FileItem
import dev.chopchop.search.search.SearchCatalog
import dev.chopchop.search.search.SettingItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FakeSettingsRepository(
    initialSettings: UserSettings = UserSettings(),
) : SettingsRepository {
    private val _userSettings = MutableStateFlow(initialSettings)
    override val userSettings: Flow<UserSettings> = _userSettings
    var clearUsageHistoryCallCount: Int = 0
        private set

    override suspend fun updateGesture(gesture: GestureType) {
        _userSettings.value = _userSettings.value.copy(selectedGesture = gesture)
    }

    override suspend fun updateSensitivity(sensitivity: GestureSensitivity) {
        _userSettings.value = _userSettings.value.copy(sensitivity = sensitivity)
    }

    override suspend fun toggleCategory(
        category: SearchCategory,
        enabled: Boolean,
    ) {
        val current = _userSettings.value.enabledCategories
        val updated = if (enabled) current + category else current - category
        _userSettings.value = _userSettings.value.copy(enabledCategories = updated)
    }

    override suspend fun updateThemeMode(themeMode: ThemeMode) {
        _userSettings.value = _userSettings.value.copy(themeMode = themeMode)
    }

    override suspend fun updateDynamicColor(enabled: Boolean) {
        _userSettings.value = _userSettings.value.copy(dynamicColor = enabled)
    }

    override suspend fun updateOnboardingCompleted(completed: Boolean) {
        _userSettings.value = _userSettings.value.copy(hasCompletedOnboarding = completed)
    }

    override suspend fun clearUsageHistory() {
        clearUsageHistoryCallCount++
    }

    override suspend fun setAppHidden(
        packageName: String,
        hidden: Boolean,
    ) {
        val current = _userSettings.value.hiddenApps
        val updated = if (hidden) current + packageName else current - packageName
        _userSettings.value = _userSettings.value.copy(hiddenApps = updated)
    }

    override suspend fun updateHiddenApps(hiddenApps: Set<String>) {
        _userSettings.value = _userSettings.value.copy(hiddenApps = hiddenApps)
    }
}

private class FakeMotionHardwareAdapter : MotionHardwareAdapter {
    override fun updateSensorSubscriptions(
        needAccelerometer: Boolean,
        needGyroscope: Boolean,
    ): SensorSubscriptionState =
        SensorSubscriptionState(
            accelerometerActive = needAccelerometer,
            gyroscopeActive = needGyroscope,
        )

    override fun currentCallAudioState(): CallAudioState = CallAudioState.NORMAL

    override fun performTriggerHaptic() {}

    override fun launchOverlay() {}
}

private class FakeSearchCatalog(
    initialApps: List<AppItem> = emptyList(),
) : SearchCatalog {
    private val _snapshot = MutableStateFlow(CatalogSnapshot(apps = initialApps))
    override val snapshot: StateFlow<CatalogSnapshot> = _snapshot
    var warmUpCallCount: Int = 0
        private set

    override fun warmUp() {
        warmUpCallCount++
    }

    override fun refreshIfNeeded() {}

    override fun forceRefresh() {}

    override fun launchApp(app: AppItem): Boolean = false

    override fun launchSetting(setting: SettingItem): Boolean = false

    override fun dialContact(contact: ContactItem): Boolean = false

    override fun messageContact(contact: ContactItem): Boolean = false

    override fun openFile(file: FileItem): Boolean = false
}

class FakeDeviceReadinessReader(
    override var manufacturer: String = "Nothing",
    var status: PermissionStatus = PermissionStatus(),
) : DeviceReadinessReader {
    override fun readPermissionStatus(): PermissionStatus = status
}

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var fakeRepository: FakeSettingsRepository
    private lateinit var fakeReadiness: FakeDeviceReadinessReader
    private lateinit var motionSession: MotionSession
    private lateinit var viewModel: SettingsViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        DiagnosticsLogger.resetForTesting()
        DiagnosticsLogger.ioDispatcher = Dispatchers.Unconfined
        fakeRepository = FakeSettingsRepository()
        fakeReadiness = FakeDeviceReadinessReader()
        motionSession =
            MotionSession(
                elapsedRealtimeMs = { 1_000L },
                currentTimeMillis = { 10_000L },
            )
        viewModel =
            SettingsViewModel(
                repository = fakeRepository,
                readinessReader = fakeReadiness,
                motionSession = motionSession,
                cacheDirProvider = { tempFolder.root },
            )
    }

    @After
    fun tearDown() {
        DiagnosticsLogger.resetForTesting()
        DiagnosticsLogger.ioDispatcher = Dispatchers.IO
        Dispatchers.resetMain()
    }

    @Test
    fun initialState_hasLoadingTrueBeforeEmission() {
        val coldRepository =
            object : SettingsRepository by fakeRepository {
                override val userSettings: Flow<UserSettings> = kotlinx.coroutines.flow.emptyFlow()
            }
        val vm =
            SettingsViewModel(
                repository = coldRepository,
                readinessReader = fakeReadiness,
                motionSession = motionSession,
                cacheDirProvider = { tempFolder.root },
            )
        assertTrue(vm.uiState.value.isLoading)
    }

    @Test
    fun initialState_emitsDefaultSettings() =
        runTest {
            val state = viewModel.uiState.value
            assertEquals(UserSettings(), state.userSettings)
            assertFalse(state.isLoading)
        }

    @Test
    fun selectGesture_updatesSelectedGesture() =
        runTest {
            viewModel.onAction(SettingsAction.SelectGesture(GestureType.DOUBLE_WRIST_TWIST))
            assertEquals(
                GestureType.DOUBLE_WRIST_TWIST,
                viewModel.uiState.value.userSettings.selectedGesture,
            )
        }

    @Test
    fun changeSensitivity_updatesSensitivity() =
        runTest {
            viewModel.onAction(SettingsAction.ChangeSensitivity(GestureSensitivity.HIGH))
            assertEquals(
                GestureSensitivity.HIGH,
                viewModel.uiState.value.userSettings.sensitivity,
            )
        }

    @Test
    fun toggleCategory_disablesAndEnablesCategory() =
        runTest {
            viewModel.onAction(SettingsAction.ToggleCategory(SearchCategory.APPS, false))
            assertFalse(
                viewModel.uiState.value.userSettings.enabledCategories
                    .contains(SearchCategory.APPS),
            )

            viewModel.onAction(SettingsAction.ToggleCategory(SearchCategory.APPS, true))
            assertTrue(
                viewModel.uiState.value.userSettings.enabledCategories
                    .contains(SearchCategory.APPS),
            )
        }

    @Test
    fun selectThemeMode_updatesThemeMode() =
        runTest {
            viewModel.onAction(SettingsAction.SelectThemeMode(ThemeMode.DARK))
            assertEquals(
                ThemeMode.DARK,
                viewModel.uiState.value.userSettings.themeMode,
            )
        }

    @Test
    fun toggleDynamicColor_updatesDynamicColor() =
        runTest {
            viewModel.onAction(SettingsAction.ToggleDynamicColor(false))
            assertFalse(viewModel.uiState.value.userSettings.dynamicColor)

            viewModel.onAction(SettingsAction.ToggleDynamicColor(true))
            assertTrue(viewModel.uiState.value.userSettings.dynamicColor)
        }

    @Test
    fun finishOnboarding_updatesFlagDisablesPracticeAndEmitsServiceAndOverlayEffects() =
        runTest {
            val effects = mutableListOf<ControlCenterEffect>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.effects.collect { effects.add(it) }
            }

            viewModel.onAction(SettingsAction.TogglePracticeMode(true))
            assertTrue(viewModel.uiState.value.isPracticeMode)
            assertFalse(viewModel.uiState.value.userSettings.hasCompletedOnboarding)

            viewModel.onOnboardingAction(OnboardingAction.FinishOnboarding)

            assertTrue(viewModel.uiState.value.userSettings.hasCompletedOnboarding)
            assertFalse(viewModel.uiState.value.isPracticeMode)
            assertEquals(
                listOf(
                    ControlCenterEffect.SetMotionServiceEnabled(true),
                    ControlCenterEffect.OpenOverlay,
                ),
                effects,
            )
        }

    @Test
    fun readinessAndOemGuide_resolvesManufacturerAndUpdatesDegradationWarningsOnRefresh() =
        runTest {
            assertEquals(OemBrand.NOTHING, viewModel.uiState.value.oemGuide.brand)
            assertEquals(4, viewModel.uiState.value.degradationWarnings.size)

            fakeReadiness.status =
                PermissionStatus(
                    hasOverlayPermission = true,
                    hasNotificationPermission = true,
                    isIgnoringBatteryOptimizations = true,
                    hasContactsPermission = true,
                    hasAllFilesPermission = true,
                )
            viewModel.refreshReadiness()

            val state = viewModel.uiState.value
            assertTrue(state.degradationWarnings.isEmpty())
            assertTrue(state.permissionStatus.allGranted)
        }

    @Test
    fun onboardingRouting_tracksFirstRunCompletionAndManualReopen() =
        runTest {
            assertFalse(viewModel.uiState.value.userSettings.hasCompletedOnboarding)
            assertTrue(viewModel.uiState.value.shouldShowOnboarding)
            assertFalse(viewModel.uiState.value.isOnboardingManualOpen)

            viewModel.onOnboardingAction(OnboardingAction.FinishOnboarding)
            assertTrue(viewModel.uiState.value.userSettings.hasCompletedOnboarding)
            assertFalse(viewModel.uiState.value.shouldShowOnboarding)
            assertFalse(viewModel.uiState.value.isOnboardingManualOpen)

            viewModel.onAction(SettingsAction.OpenOnboarding)
            assertTrue(viewModel.uiState.value.isOnboardingManualOpen)
            assertTrue(viewModel.uiState.value.shouldShowOnboarding)

            viewModel.onOnboardingAction(OnboardingAction.FinishOnboarding)
            assertFalse(viewModel.uiState.value.isOnboardingManualOpen)
            assertFalse(viewModel.uiState.value.shouldShowOnboarding)
        }

    @Test
    fun practiceModeAndHostStop_coordinatesMotionSessionAndUsesSelectedSettings() =
        runTest {
            viewModel.onAction(SettingsAction.SelectGesture(GestureType.DOUBLE_WRIST_TWIST))
            viewModel.onAction(SettingsAction.ChangeSensitivity(GestureSensitivity.HIGH))

            viewModel.onAction(SettingsAction.TogglePracticeMode(true))
            assertTrue(viewModel.uiState.value.isPracticeMode)

            viewModel.onAction(SettingsAction.SimulatePracticeTrigger)
            val trigger = viewModel.uiState.value.lastPracticeTrigger
            assertNotNull(trigger)
            assertEquals(GestureType.DOUBLE_WRIST_TWIST, trigger?.gesture)
            assertEquals("rad/s", trigger?.unit)

            viewModel.onHostStopped()
            assertFalse(viewModel.uiState.value.isPracticeMode)
            assertNull(viewModel.uiState.value.lastPracticeTrigger)
        }

    @Test
    fun csvRecordingAndDiagnosticsActions_exportFilesEmitEffectsAndClearLogs() =
        runTest {
            val effects = mutableListOf<ControlCenterEffect>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.effects.collect { effects.add(it) }
            }

            viewModel.onAction(SettingsAction.StartCsvRecording)
            assertTrue(viewModel.uiState.value.isRecordingCsv)

            motionSession.onAccelerometerSample(1f, 2f, 9.8f, 1_000_000L)
            assertEquals(1, viewModel.uiState.value.recordedSampleCount)

            viewModel.onAction(SettingsAction.StopAndShareCsv)
            assertFalse(viewModel.uiState.value.isRecordingCsv)
            val csvEffect = effects.filterIsInstance<ControlCenterEffect.ShareCsvFile>().firstOrNull()
            assertNotNull(csvEffect)
            assertTrue(csvEffect!!.file.exists())
            assertTrue(csvEffect.file.length() > 0)

            DiagnosticsLogger.info("Test", "Hello world")
            viewModel.onAction(SettingsAction.ShareDiagnosticsLog)
            val logEffect =
                effects.filterIsInstance<ControlCenterEffect.ShareDiagnosticsLogFile>().firstOrNull()
            assertNotNull(logEffect)
            assertTrue(logEffect!!.file.exists())
            assertTrue(logEffect.file.readText().contains("Hello world"))

            viewModel.onAction(SettingsAction.ClearDiagnosticsLog)
            assertTrue(DiagnosticsLogger.entries.value.isEmpty())
        }

    @Test
    fun platformEffects_emittedForServiceOverlayBackgroundTestAndPermissionActions() =
        runTest {
            val effects = mutableListOf<ControlCenterEffect>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.effects.collect { effects.add(it) }
            }

            viewModel.onAction(SettingsAction.ToggleService(true))
            viewModel.onAction(SettingsAction.OpenOverlay)
            viewModel.onAction(SettingsAction.TestBackgroundLaunch)
            viewModel.onOnboardingAction(OnboardingAction.RequestOverlayPermission)
            viewModel.onOnboardingAction(OnboardingAction.RequestNotificationPermission)
            viewModel.onOnboardingAction(OnboardingAction.RequestBatteryExemption)
            viewModel.onOnboardingAction(OnboardingAction.OpenAppBatterySettings)
            viewModel.onOnboardingAction(OnboardingAction.RequestContactsPermission)
            viewModel.onOnboardingAction(OnboardingAction.RequestAllFilesPermission)

            assertEquals(
                listOf(
                    ControlCenterEffect.SetMotionServiceEnabled(true),
                    ControlCenterEffect.OpenOverlay,
                    ControlCenterEffect.ScheduleBackgroundOverlayTest,
                    ControlCenterEffect.RequestOverlayPermission,
                    ControlCenterEffect.RequestNotificationPermission,
                    ControlCenterEffect.RequestBatteryExemption,
                    ControlCenterEffect.OpenAppBatterySettings,
                    ControlCenterEffect.RequestContactsPermission,
                    ControlCenterEffect.RequestAllFilesPermission,
                ),
                effects,
            )
        }

    @Test
    fun requestUsageAccessPermission_emitsRequestUsageAccessPermissionEffect() =
        runTest {
            val effects = mutableListOf<ControlCenterEffect>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.effects.collect { effects.add(it) }
            }

            viewModel.onAction(SettingsAction.RequestUsageAccessPermission)

            assertEquals(
                listOf(ControlCenterEffect.RequestUsageAccessPermission),
                effects,
            )
        }

    @Test
    fun deviceReadiness_transitionsAcrossPermissionServiceAndSensorStates() =
        runTest {
            assertEquals(DeviceReadiness.NEEDS_PERMISSION, viewModel.uiState.value.readiness)

            fakeReadiness.status = PermissionStatus(hasOverlayPermission = true)
            viewModel.refreshReadiness()
            assertEquals(DeviceReadiness.STANDBY, viewModel.uiState.value.readiness)

            val adapter = FakeMotionHardwareAdapter()
            motionSession.attachHardware(
                adapter = adapter,
                isInteractive = false,
                isKeyguardLocked = false,
            )
            assertEquals(DeviceReadiness.SENSOR_INACTIVE, viewModel.uiState.value.readiness)

            motionSession.updateDeviceInteractiveState(
                isInteractive = true,
                isKeyguardLocked = false,
            )
            assertEquals(DeviceReadiness.READY, viewModel.uiState.value.readiness)

            motionSession.detachHardware(adapter)
            assertEquals(DeviceReadiness.STANDBY, viewModel.uiState.value.readiness)
        }

    @Test
    fun clearUsageHistoryAndToggleAppHidden_updateRepositoryAndUiState() =
        runTest {
            assertFalse(viewModel.uiState.value.usageHistoryCleared)
            viewModel.onAction(SettingsAction.ClearUsageHistory)
            assertEquals(1, fakeRepository.clearUsageHistoryCallCount)
            assertTrue(viewModel.uiState.value.usageHistoryCleared)

            viewModel.onAction(SettingsAction.ToggleAppHidden("com.example.hidden", true))
            assertTrue(
                viewModel.uiState.value.userSettings.hiddenApps
                    .contains("com.example.hidden"),
            )

            viewModel.onAction(SettingsAction.ToggleAppHidden("com.example.hidden", false))
            assertFalse(
                viewModel.uiState.value.userSettings.hiddenApps
                    .contains("com.example.hidden"),
            )
        }

    @Test
    fun onboardingPracticeAndDontKillMyAppActions_coordinateMotionSessionAndEmitEffects() =
        runTest {
            val effects = mutableListOf<ControlCenterEffect>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.effects.collect { effects.add(it) }
            }

            fakeReadiness.status = PermissionStatus(hasOverlayPermission = true)
            viewModel.refreshReadiness()

            viewModel.onAction(SettingsAction.SelectGesture(GestureType.DOUBLE_WRIST_TWIST))
            viewModel.onAction(SettingsAction.ChangeSensitivity(GestureSensitivity.HIGH))

            viewModel.onOnboardingAction(OnboardingAction.TogglePracticeMode(true))
            assertTrue(viewModel.uiState.value.isPracticeMode)
            assertTrue(viewModel.uiState.value.onboardingUiState.isPracticeMode)
            assertEquals(GestureType.DOUBLE_WRIST_TWIST, viewModel.uiState.value.onboardingUiState.selectedGesture)
            assertEquals(GestureSensitivity.HIGH, viewModel.uiState.value.onboardingUiState.sensitivity)
            assertEquals(
                listOf(ControlCenterEffect.SetMotionServiceEnabled(true)),
                effects,
            )

            viewModel.onOnboardingAction(OnboardingAction.SimulatePracticeTrigger)
            val trigger = viewModel.uiState.value.onboardingUiState.lastPracticeTrigger
            assertNotNull(trigger)
            assertEquals(GestureType.DOUBLE_WRIST_TWIST, trigger?.gesture)

            viewModel.onOnboardingAction(OnboardingAction.OpenDontKillMyApp("https://dontkillmyapp.com/nothing"))
            assertEquals(
                ControlCenterEffect.OpenUrl("https://dontkillmyapp.com/nothing"),
                effects.last(),
            )
        }

    @Test
    fun settingsPermissionActions_emitMatchingControlCenterEffects() =
        runTest {
            val effects = mutableListOf<ControlCenterEffect>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.effects.collect { effects.add(it) }
            }

            viewModel.onAction(SettingsAction.RequestOverlayPermission)
            viewModel.onAction(SettingsAction.RequestNotificationPermission)
            viewModel.onAction(SettingsAction.RequestBatteryExemption)

            assertEquals(
                listOf(
                    ControlCenterEffect.RequestOverlayPermission,
                    ControlCenterEffect.RequestNotificationPermission,
                    ControlCenterEffect.RequestBatteryExemption,
                ),
                effects,
            )
        }

    @Test
    fun searchCatalog_warmsUpAndExposesSortedAvailableApps() =
        runTest {
            val zebra = AppItem(label = "Zebra", packageName = "com.example.zebra", className = "Main")
            val alpha = AppItem(label = "alpha", packageName = "com.example.alpha", className = "Main")
            val catalog = FakeSearchCatalog(initialApps = listOf(zebra, alpha))

            val vm =
                SettingsViewModel(
                    repository = fakeRepository,
                    readinessReader = fakeReadiness,
                    motionSession = motionSession,
                    cacheDirProvider = { tempFolder.root },
                    searchCatalog = catalog,
                )

            assertEquals(1, catalog.warmUpCallCount)
            assertEquals(listOf(alpha, zebra), vm.uiState.value.availableApps)
        }
}
