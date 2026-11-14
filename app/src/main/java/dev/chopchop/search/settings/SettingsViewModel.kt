package dev.chopchop.search.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.chopchop.search.data.GestureSensitivity
import dev.chopchop.search.data.GestureType
import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.data.SettingsRepository
import dev.chopchop.search.data.ThemeMode
import dev.chopchop.search.data.UserSettings
import dev.chopchop.search.diagnostics.DiagnosticsLogger
import dev.chopchop.search.gesture.MotionSession
import dev.chopchop.search.gesture.PracticeTriggerEvent
import dev.chopchop.search.onboarding.DeviceReadinessReader
import dev.chopchop.search.onboarding.OemBatteryGuide
import dev.chopchop.search.onboarding.OemBatteryGuideResolver
import dev.chopchop.search.onboarding.OnboardingAction
import dev.chopchop.search.onboarding.OnboardingUiState
import dev.chopchop.search.onboarding.PermissionStatus
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

private object EmptyDeviceReadinessReader : DeviceReadinessReader {
    override val manufacturer: String = "generic"

    override fun readPermissionStatus(): PermissionStatus = PermissionStatus()
}

data class SettingsUiState(
    val userSettings: UserSettings = UserSettings(),
    val isLoading: Boolean = false,
    val permissionStatus: PermissionStatus = PermissionStatus(),
    val oemGuide: OemBatteryGuide = OemBatteryGuideResolver.forManufacturer("generic"),
    val degradationWarnings: List<String> = emptyList(),
    val isOnboardingManualOpen: Boolean = false,
    val isServiceRunning: Boolean = false,
    val isSensorListening: Boolean = false,
    val isPracticeMode: Boolean = false,
    val lastPracticeTrigger: PracticeTriggerEvent? = null,
    val isRecordingCsv: Boolean = false,
    val recordedSampleCount: Int = 0,
) {
    val shouldShowOnboarding: Boolean
        get() = !isLoading && (!userSettings.hasCompletedOnboarding || isOnboardingManualOpen)

    val onboardingUiState: OnboardingUiState
        get() =
            OnboardingUiState(
                permissionStatus = permissionStatus,
                oemGuide = oemGuide,
            )
}

sealed interface SettingsAction {
    data class SelectGesture(
        val gesture: GestureType,
    ) : SettingsAction

    data class ChangeSensitivity(
        val sensitivity: GestureSensitivity,
    ) : SettingsAction

    data class ToggleCategory(
        val category: SearchCategory,
        val enabled: Boolean,
    ) : SettingsAction

    data class SelectThemeMode(
        val themeMode: ThemeMode,
    ) : SettingsAction

    data class ToggleDynamicColor(
        val enabled: Boolean,
    ) : SettingsAction

    data class ToggleService(
        val enabled: Boolean,
    ) : SettingsAction

    data object OpenOverlay : SettingsAction

    data object OpenOnboarding : SettingsAction

    data class TogglePracticeMode(
        val enabled: Boolean,
    ) : SettingsAction

    data object SimulatePracticeTrigger : SettingsAction

    data object StartCsvRecording : SettingsAction

    data object StopAndShareCsv : SettingsAction

    data object ShareDiagnosticsLog : SettingsAction

    data object ClearDiagnosticsLog : SettingsAction

    data object TestBackgroundLaunch : SettingsAction

    data object RequestUsageAccessPermission : SettingsAction
}

sealed interface ControlCenterEffect {
    data class SetMotionServiceEnabled(
        val enabled: Boolean,
    ) : ControlCenterEffect

    data object OpenOverlay : ControlCenterEffect

    data object ScheduleBackgroundOverlayTest : ControlCenterEffect

    data class ShareCsvFile(
        val file: File,
    ) : ControlCenterEffect

    data class ShareDiagnosticsLogFile(
        val file: File,
    ) : ControlCenterEffect

    data object RequestOverlayPermission : ControlCenterEffect

    data object RequestNotificationPermission : ControlCenterEffect

    data object RequestBatteryExemption : ControlCenterEffect

    data object OpenAppBatterySettings : ControlCenterEffect

    data object RequestContactsPermission : ControlCenterEffect

    data object RequestAllFilesPermission : ControlCenterEffect

    data object RequestUsageAccessPermission : ControlCenterEffect
}

class SettingsViewModel(
    private val repository: SettingsRepository,
    private val readinessReader: DeviceReadinessReader = EmptyDeviceReadinessReader,
    private val motionSession: MotionSession = MotionSession.default,
    private val cacheDirProvider: () -> File = { File(System.getProperty("java.io.tmpdir") ?: ".") },
) : ViewModel() {
    private val resolvedOemGuide: OemBatteryGuide =
        OemBatteryGuideResolver.forManufacturer(readinessReader.manufacturer)

    private val permissionStatusFlow = MutableStateFlow(readinessReader.readPermissionStatus())

    private val manualOnboardingOpenFlow = MutableStateFlow(false)

    private val _effects =
        MutableSharedFlow<ControlCenterEffect>(
            extraBufferCapacity = 8,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )
    val effects: SharedFlow<ControlCenterEffect> = _effects.asSharedFlow()

    val livePracticeReading: StateFlow<Float> = motionSession.livePracticeReading

    val uiState: StateFlow<SettingsUiState> =
        combine(
            repository.userSettings,
            permissionStatusFlow,
            manualOnboardingOpenFlow,
            motionSession.state,
        ) { settings, permissions, manualOpen, motionState ->
            SettingsUiState(
                userSettings = settings,
                isLoading = false,
                permissionStatus = permissions,
                oemGuide = resolvedOemGuide,
                degradationWarnings = permissions.degradationWarnings(),
                isOnboardingManualOpen = manualOpen,
                isServiceRunning = motionState.isServiceRunning,
                isSensorListening = motionState.sensorListenersActive,
                isPracticeMode = motionState.isPracticeMode,
                lastPracticeTrigger = motionState.lastPracticeTrigger,
                isRecordingCsv = motionState.isRecordingCsv,
                recordedSampleCount = motionState.recordedSampleCount,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue =
                SettingsUiState(
                    isLoading = true,
                    permissionStatus = permissionStatusFlow.value,
                    oemGuide = resolvedOemGuide,
                    degradationWarnings = permissionStatusFlow.value.degradationWarnings(),
                    isServiceRunning = motionSession.state.value.isServiceRunning,
                    isSensorListening = motionSession.state.value.sensorListenersActive,
                    isPracticeMode = motionSession.state.value.isPracticeMode,
                    lastPracticeTrigger = motionSession.state.value.lastPracticeTrigger,
                    isRecordingCsv = motionSession.state.value.isRecordingCsv,
                    recordedSampleCount = motionSession.state.value.recordedSampleCount,
                ),
        )

    fun onAction(action: SettingsAction) {
        when (action) {
            is SettingsAction.SelectGesture -> {
                viewModelScope.launch { repository.updateGesture(action.gesture) }
            }
            is SettingsAction.ChangeSensitivity -> {
                viewModelScope.launch { repository.updateSensitivity(action.sensitivity) }
            }
            is SettingsAction.ToggleCategory -> {
                viewModelScope.launch { repository.toggleCategory(action.category, action.enabled) }
            }
            is SettingsAction.SelectThemeMode -> {
                viewModelScope.launch { repository.updateThemeMode(action.themeMode) }
            }
            is SettingsAction.ToggleDynamicColor -> {
                viewModelScope.launch { repository.updateDynamicColor(action.enabled) }
            }
            is SettingsAction.ToggleService -> {
                _effects.tryEmit(ControlCenterEffect.SetMotionServiceEnabled(action.enabled))
            }
            SettingsAction.OpenOverlay -> {
                _effects.tryEmit(ControlCenterEffect.OpenOverlay)
            }
            SettingsAction.OpenOnboarding -> {
                manualOnboardingOpenFlow.value = true
            }
            is SettingsAction.TogglePracticeMode -> {
                motionSession.setPracticeMode(action.enabled)
            }
            SettingsAction.SimulatePracticeTrigger -> {
                val settings = uiState.value.userSettings
                motionSession.simulatePracticeTrigger(
                    gesture = settings.selectedGesture,
                    sensitivity = settings.sensitivity,
                )
            }
            SettingsAction.StartCsvRecording -> {
                motionSession.startCsvRecording()
            }
            SettingsAction.StopAndShareCsv -> {
                val csvFile = motionSession.stopAndExportCsv(cacheDirProvider())
                if (csvFile != null && csvFile.exists()) {
                    _effects.tryEmit(ControlCenterEffect.ShareCsvFile(csvFile))
                }
            }
            SettingsAction.ShareDiagnosticsLog -> {
                val logFile = DiagnosticsLogger.exportToFile(cacheDirProvider())
                _effects.tryEmit(ControlCenterEffect.ShareDiagnosticsLogFile(logFile))
            }
            SettingsAction.ClearDiagnosticsLog -> {
                DiagnosticsLogger.clear(cacheDirProvider())
            }
            SettingsAction.TestBackgroundLaunch -> {
                _effects.tryEmit(ControlCenterEffect.ScheduleBackgroundOverlayTest)
            }
            SettingsAction.RequestUsageAccessPermission -> {
                _effects.tryEmit(ControlCenterEffect.RequestUsageAccessPermission)
            }
        }
    }

    fun onOnboardingAction(action: OnboardingAction) {
        when (action) {
            OnboardingAction.RequestOverlayPermission -> {
                _effects.tryEmit(ControlCenterEffect.RequestOverlayPermission)
            }
            OnboardingAction.RequestNotificationPermission -> {
                _effects.tryEmit(ControlCenterEffect.RequestNotificationPermission)
            }
            OnboardingAction.RequestBatteryExemption -> {
                _effects.tryEmit(ControlCenterEffect.RequestBatteryExemption)
            }
            OnboardingAction.OpenAppBatterySettings -> {
                _effects.tryEmit(ControlCenterEffect.OpenAppBatterySettings)
            }
            OnboardingAction.RequestContactsPermission -> {
                _effects.tryEmit(ControlCenterEffect.RequestContactsPermission)
            }
            OnboardingAction.RequestAllFilesPermission -> {
                _effects.tryEmit(ControlCenterEffect.RequestAllFilesPermission)
            }
            OnboardingAction.FinishOnboarding -> {
                manualOnboardingOpenFlow.value = false
                viewModelScope.launch {
                    repository.updateOnboardingCompleted(true)
                }
                _effects.tryEmit(ControlCenterEffect.SetMotionServiceEnabled(true))
            }
        }
    }

    fun refreshReadiness() {
        permissionStatusFlow.value = readinessReader.readPermissionStatus()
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
                        ) as T
                    }
                    throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                }
            }
    }
}
