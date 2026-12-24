package dev.chopchop.search.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.chopchop.search.data.SettingsRepository
import dev.chopchop.search.diagnostics.DiagnosticsLogger
import dev.chopchop.search.gesture.MotionSession
import dev.chopchop.search.onboarding.DeviceReadinessReader
import dev.chopchop.search.onboarding.OemBatteryGuide
import dev.chopchop.search.onboarding.OemBatteryGuideResolver
import dev.chopchop.search.onboarding.OnboardingAction
import dev.chopchop.search.onboarding.PermissionStatus
import dev.chopchop.search.search.AppItem
import dev.chopchop.search.search.SearchCatalog
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private object EmptyDeviceReadinessReader : DeviceReadinessReader {
    override val manufacturer: String = "generic"

    override fun readPermissionStatus(): PermissionStatus = PermissionStatus()
}

class SettingsViewModel(
    private val repository: SettingsRepository,
    private val readinessReader: DeviceReadinessReader = EmptyDeviceReadinessReader,
    private val motionSession: MotionSession = MotionSession.default,
    private val cacheDirProvider: () -> File = { File(System.getProperty("java.io.tmpdir") ?: ".") },
    private val searchCatalog: SearchCatalog? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val resolvedOemGuide: OemBatteryGuide =
        OemBatteryGuideResolver.forManufacturer(readinessReader.manufacturer)

    private val permissionStatusFlow = MutableStateFlow(PermissionStatus())
    private val manualOnboardingOpenFlow = MutableStateFlow(false)
    private val usageHistoryClearedFlow = MutableStateFlow(false)

    private val availableAppsFlow: Flow<List<AppItem>> =
        searchCatalog?.snapshot?.map { it.apps }?.distinctUntilChanged()
            ?: flowOf(emptyList())

    private val _effects =
        MutableSharedFlow<ControlCenterEffect>(
            extraBufferCapacity = 8,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )
    val effects: SharedFlow<ControlCenterEffect> = _effects.asSharedFlow()

    val livePracticeReading: StateFlow<Float> = motionSession.livePracticeReading

    init {
        searchCatalog?.warmUp()
        refreshReadiness()
    }

    val uiState: StateFlow<SettingsUiState> =
        combine(
            repository.userSettings,
            permissionStatusFlow,
            manualOnboardingOpenFlow,
            motionSession.state,
            combine(availableAppsFlow, usageHistoryClearedFlow, ::Pair),
        ) { settings, permissions, manualOpen, motionState, (availableApps, usageHistoryCleared) ->
            SettingsUiState(
                userSettings = settings,
                isLoading = false,
                permissionStatus = permissions,
                oemGuide = resolvedOemGuide,
                degradationWarnings = permissions.degradationWarnings(),
                degradationWarningResIds = permissions.degradationWarningResIds(),
                isOnboardingManualOpen = manualOpen,
                isServiceRunning = motionState.isServiceRunning,
                isSensorListening = motionState.sensorListenersActive,
                isPracticeMode = motionState.isPracticeMode,
                lastPracticeTrigger = motionState.lastPracticeTrigger,
                isRecordingCsv = motionState.isRecordingCsv,
                recordedSampleCount = motionState.recordedSampleCount,
                availableApps = availableApps,
                usageHistoryCleared = usageHistoryCleared,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue =
                SettingsUiState(
                    isLoading = true,
                    permissionStatus = permissionStatusFlow.value,
                    oemGuide = resolvedOemGuide,
                    degradationWarnings = permissionStatusFlow.value.degradationWarnings(),
                    degradationWarningResIds = permissionStatusFlow.value.degradationWarningResIds(),
                    isServiceRunning = motionSession.state.value.isServiceRunning,
                    isSensorListening = motionSession.state.value.sensorListenersActive,
                    isPracticeMode = motionSession.state.value.isPracticeMode,
                    lastPracticeTrigger = motionSession.state.value.lastPracticeTrigger,
                    isRecordingCsv = motionSession.state.value.isRecordingCsv,
                    recordedSampleCount = motionSession.state.value.recordedSampleCount,
                    availableApps =
                        searchCatalog
                            ?.snapshot
                            ?.value
                            ?.apps
                            .orEmpty(),
                ),
        )

    fun onAction(action: SettingsAction) {
        when (action) {
            is SettingsAction.SelectGesture -> viewModelScope.launch { repository.updateGesture(action.gesture) }
            is SettingsAction.ChangeSensitivity -> viewModelScope.launch { repository.updateSensitivity(action.sensitivity) }
            is SettingsAction.ToggleCategory ->
                viewModelScope.launch { repository.toggleCategory(action.category, action.enabled) }
            is SettingsAction.SelectThemeMode -> viewModelScope.launch { repository.updateThemeMode(action.themeMode) }
            is SettingsAction.ToggleDynamicColor -> viewModelScope.launch { repository.updateDynamicColor(action.enabled) }
            is SettingsAction.ToggleService -> _effects.tryEmit(ControlCenterEffect.SetMotionServiceEnabled(action.enabled))
            SettingsAction.OpenOverlay -> _effects.tryEmit(ControlCenterEffect.OpenOverlay)
            SettingsAction.OpenOnboarding -> manualOnboardingOpenFlow.value = true
            is SettingsAction.TogglePracticeMode -> motionSession.setPracticeMode(action.enabled)
            SettingsAction.StartCsvRecording -> motionSession.startCsvRecording()
            SettingsAction.StopAndShareCsv -> {
                viewModelScope.launch {
                    val cacheDir = withContext(ioDispatcher) { cacheDirProvider() }
                    val csvFile = motionSession.stopAndExportCsv(cacheDir)
                    if (csvFile != null && csvFile.exists()) {
                        _effects.tryEmit(ControlCenterEffect.ShareCsvFile(csvFile))
                    }
                }
            }
            SettingsAction.ShareDiagnosticsLog -> {
                viewModelScope.launch {
                    val cacheDir = withContext(ioDispatcher) { cacheDirProvider() }
                    val logFile = DiagnosticsLogger.exportToFile(cacheDir)
                    if (logFile != null && logFile.exists()) {
                        _effects.tryEmit(ControlCenterEffect.ShareDiagnosticsLogFile(logFile))
                    }
                }
            }
            SettingsAction.ClearDiagnosticsLog -> {
                viewModelScope.launch {
                    val cacheDir = withContext(ioDispatcher) { cacheDirProvider() }
                    DiagnosticsLogger.clear(cacheDir)
                }
            }
            SettingsAction.TestBackgroundLaunch -> _effects.tryEmit(ControlCenterEffect.ScheduleBackgroundOverlayTest)
            SettingsAction.RequestUsageAccessPermission -> _effects.tryEmit(ControlCenterEffect.RequestUsageAccessPermission)
            SettingsAction.RequestOverlayPermission -> _effects.tryEmit(ControlCenterEffect.RequestOverlayPermission)
            SettingsAction.RequestNotificationPermission -> _effects.tryEmit(ControlCenterEffect.RequestNotificationPermission)
            SettingsAction.RequestBatteryExemption -> _effects.tryEmit(ControlCenterEffect.RequestBatteryExemption)
            SettingsAction.ClearUsageHistory -> {
                viewModelScope.launch {
                    repository.clearUsageHistory()
                    usageHistoryClearedFlow.value = true
                }
            }
            is SettingsAction.ToggleAppHidden ->
                viewModelScope.launch { repository.setAppHidden(action.packageName, action.hidden) }
        }
    }

    fun onOnboardingAction(action: OnboardingAction) {
        when (action) {
            OnboardingAction.RequestOverlayPermission -> _effects.tryEmit(ControlCenterEffect.RequestOverlayPermission)
            OnboardingAction.RequestNotificationPermission -> _effects.tryEmit(ControlCenterEffect.RequestNotificationPermission)
            OnboardingAction.RequestBatteryExemption -> _effects.tryEmit(ControlCenterEffect.RequestBatteryExemption)
            OnboardingAction.OpenAppBatterySettings -> _effects.tryEmit(ControlCenterEffect.OpenAppBatterySettings)
            OnboardingAction.RequestContactsPermission -> _effects.tryEmit(ControlCenterEffect.RequestContactsPermission)
            OnboardingAction.RequestAllFilesPermission -> _effects.tryEmit(ControlCenterEffect.RequestAllFilesPermission)
            OnboardingAction.FinishOnboarding -> {
                manualOnboardingOpenFlow.value = false
                motionSession.setPracticeMode(false)
                viewModelScope.launch { repository.updateOnboardingCompleted(true) }
                _effects.tryEmit(ControlCenterEffect.SetMotionServiceEnabled(true))
            }
        }
    }

    fun refreshReadiness() {
        viewModelScope.launch {
            permissionStatusFlow.value = withContext(ioDispatcher) { readinessReader.readPermissionStatus() }
        }
    }

    fun onHostStopped() {
        motionSession.setPracticeMode(false)
    }

    companion object {
        fun provideFactory(
            repository: SettingsRepository,
            readinessReader: DeviceReadinessReader = EmptyDeviceReadinessReader,
            motionSession: MotionSession = MotionSession.default,
            cacheDirProvider: () -> File = { File(System.getProperty("java.io.tmpdir") ?: ".") },
            searchCatalog: SearchCatalog? = null,
            ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    if (modelClass.isAssignableFrom(SettingsViewModel::class.java)) {
                        return SettingsViewModel(
                            repository = repository,
                            readinessReader = readinessReader,
                            motionSession = motionSession,
                            cacheDirProvider = cacheDirProvider,
                            searchCatalog = searchCatalog,
                            ioDispatcher = ioDispatcher,
                        ) as T
                    }
                    throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                }
            }
    }
}
