package dev.chopchop.search.settings

import dev.chopchop.search.data.GestureSensitivity
import dev.chopchop.search.data.GestureType
import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.data.ThemeMode
import dev.chopchop.search.data.UserSettings
import dev.chopchop.search.gesture.PracticeTriggerEvent
import dev.chopchop.search.onboarding.OemBatteryGuide
import dev.chopchop.search.onboarding.OemBatteryGuideResolver
import dev.chopchop.search.onboarding.OnboardingUiState
import dev.chopchop.search.onboarding.PermissionStatus
import dev.chopchop.search.search.AppItem
import java.io.File

enum class DeviceReadiness {
    READY,
    NEEDS_PERMISSION,
    STANDBY,
    SENSOR_INACTIVE,
}

data class SettingsUiState(
    val userSettings: UserSettings = UserSettings(),
    val isLoading: Boolean = false,
    val permissionStatus: PermissionStatus = PermissionStatus(),
    val oemGuide: OemBatteryGuide = OemBatteryGuideResolver.forManufacturer("generic"),
    val degradationWarnings: List<String> = emptyList(),
    val degradationWarningResIds: List<Int> = emptyList(),
    val isOnboardingManualOpen: Boolean = false,
    val isServiceRunning: Boolean = false,
    val isSensorListening: Boolean = false,
    val isPracticeMode: Boolean = false,
    val lastPracticeTrigger: PracticeTriggerEvent? = null,
    val isRecordingCsv: Boolean = false,
    val recordedSampleCount: Int = 0,
    val availableApps: List<AppItem> = emptyList(),
    val usageHistoryCleared: Boolean = false,
) {
    val readiness: DeviceReadiness
        get() =
            when {
                !permissionStatus.hasOverlayPermission -> DeviceReadiness.NEEDS_PERMISSION
                !isServiceRunning -> DeviceReadiness.STANDBY
                !isSensorListening -> DeviceReadiness.SENSOR_INACTIVE
                else -> DeviceReadiness.READY
            }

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

    data object StartCsvRecording : SettingsAction

    data object StopAndShareCsv : SettingsAction

    data object ShareDiagnosticsLog : SettingsAction

    data object ClearDiagnosticsLog : SettingsAction

    data object TestBackgroundLaunch : SettingsAction

    data object RequestUsageAccessPermission : SettingsAction

    data object RequestOverlayPermission : SettingsAction

    data object RequestNotificationPermission : SettingsAction

    data object RequestBatteryExemption : SettingsAction

    data object ClearUsageHistory : SettingsAction

    data class ToggleAppHidden(
        val packageName: String,
        val hidden: Boolean,
    ) : SettingsAction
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
