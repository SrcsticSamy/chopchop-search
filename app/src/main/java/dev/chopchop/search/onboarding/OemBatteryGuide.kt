package dev.chopchop.search.onboarding

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat
import dev.chopchop.search.data.GestureSensitivity
import dev.chopchop.search.data.GestureType
import dev.chopchop.search.gesture.PracticeTriggerEvent

enum class OemBrand(
    val displayName: String,
) {
    NOTHING("Nothing OS"),
    SAMSUNG("Samsung One UI"),
    XIAOMI("Xiaomi MIUI / HyperOS"),
    ONEPLUS_OPPO("OnePlus / OxygenOS / ColorOS"),
    GOOGLE("Google Pixel"),
    GENERIC("Android Standard"),
}

data class OemBatteryGuide(
    val brand: OemBrand,
    val title: String,
    val summary: String,
    val steps: List<String>,
    val dontKillMyAppUrl: String,
)

object OemBatteryGuideResolver {
    fun forManufacturer(manufacturer: String): OemBatteryGuide =
        when (manufacturer.trim().lowercase()) {
            "nothing" ->
                OemBatteryGuide(
                    brand = OemBrand.NOTHING,
                    title = "Nothing OS Background Setup",
                    summary = "Configure Nothing OS to keep ChopChop motion detection responsive in the background.",
                    steps =
                        listOf(
                            "Open App Info -> Battery.",
                            "Select 'Unrestricted' background usage.",
                            "Disable 'Manage app if unused'.",
                        ),
                    dontKillMyAppUrl = "https://dontkillmyapp.com/nothing",
                )
            "samsung" ->
                OemBatteryGuide(
                    brand = OemBrand.SAMSUNG,
                    title = "Samsung One UI Background Setup",
                    summary = "Prevent Samsung Device Care and Sleeping Apps from pausing ChopChop background sensors.",
                    steps =
                        listOf(
                            "Open App Info -> Battery -> Select 'Unrestricted'.",
                            "Go to Settings -> Battery -> Background usage limits.",
                            "Add ChopChop Search to 'Never auto sleeping apps'.",
                        ),
                    dontKillMyAppUrl = "https://dontkillmyapp.com/samsung",
                )
            "xiaomi", "redmi", "poco" ->
                OemBatteryGuide(
                    brand = OemBrand.XIAOMI,
                    title = "Xiaomi MIUI / HyperOS Setup",
                    summary = "Grant autostart and remove battery saver restrictions to ensure reliable gestures.",
                    steps =
                        listOf(
                            "Enable 'Autostart' in App Info.",
                            "Set Battery Saver to 'No restrictions'.",
                            "Lock ChopChop in Recent Apps if needed.",
                        ),
                    dontKillMyAppUrl = "https://dontkillmyapp.com/xiaomi",
                )
            "oneplus", "oppo", "realme" ->
                OemBatteryGuide(
                    brand = OemBrand.ONEPLUS_OPPO,
                    title = "OnePlus / OxygenOS Background Setup",
                    summary = "Allow background activity and auto-launch so chop motion stays awake.",
                    steps =
                        listOf(
                            "Open App Info -> Battery usage.",
                            "Enable 'Allow background activity' and 'Allow auto-launch'.",
                        ),
                    dontKillMyAppUrl = "https://dontkillmyapp.com/oneplus",
                )
            "google" ->
                OemBatteryGuide(
                    brand = OemBrand.GOOGLE,
                    title = "Google Pixel Background Setup",
                    summary = "Set battery usage to Unrestricted for uninterrupted foreground and gesture service operation.",
                    steps =
                        listOf(
                            "Open App Info -> App battery usage.",
                            "Tap 'Allow background usage' and select 'Unrestricted'.",
                        ),
                    dontKillMyAppUrl = "https://dontkillmyapp.com/google",
                )
            else ->
                OemBatteryGuide(
                    brand = OemBrand.GENERIC,
                    title = "Android Background Setup",
                    summary = "Disable battery optimization so Android doesn't put ChopChop sensor listeners to sleep.",
                    steps =
                        listOf(
                            "Tap 'Allow Unrestricted Battery' above.",
                            "In System Settings -> Apps -> ChopChop Search -> Battery, select 'Unrestricted'.",
                        ),
                    dontKillMyAppUrl = "https://dontkillmyapp.com",
                )
        }
}

data class PermissionStatus(
    val hasOverlayPermission: Boolean = false,
    val hasNotificationPermission: Boolean = false,
    val isIgnoringBatteryOptimizations: Boolean = false,
    val hasContactsPermission: Boolean = false,
    val hasAllFilesPermission: Boolean = false,
    val hasUsageAccessPermission: Boolean = false,
) {
    val requiredGranted: Boolean
        get() = hasOverlayPermission

    val allGranted: Boolean
        get() =
            hasOverlayPermission &&
                hasNotificationPermission &&
                isIgnoringBatteryOptimizations &&
                hasContactsPermission &&
                hasAllFilesPermission

    val grantedCount: Int
        get() =
            listOf(
                hasOverlayPermission,
                hasNotificationPermission,
                isIgnoringBatteryOptimizations,
                hasContactsPermission,
                hasAllFilesPermission,
            ).count { it }

    val totalCount: Int get() = 5

    fun degradationWarnings(): List<String> {
        val warnings = mutableListOf<String>()
        if (!hasOverlayPermission) {
            warnings.add("Overlay permission required to summon search over other apps.")
        }
        if (!isIgnoringBatteryOptimizations) {
            warnings.add("Battery optimization active: OEM task killer may pause motion detection.")
        }
        if (!hasContactsPermission) {
            warnings.add("Contacts access skipped: Contacts category hidden from search.")
        }
        if (!hasAllFilesPermission) {
            warnings.add("All Files access skipped: File search limited to MediaStore media.")
        }
        return warnings
    }
}

data class OnboardingUiState(
    val permissionStatus: PermissionStatus = PermissionStatus(),
    val oemGuide: OemBatteryGuide = OemBatteryGuideResolver.forManufacturer("generic"),
    val selectedGesture: GestureType = GestureType.DOUBLE_CHOP,
    val sensitivity: GestureSensitivity = GestureSensitivity.MEDIUM,
    val isServiceRunning: Boolean = false,
    val isSensorListening: Boolean = false,
    val isPracticeMode: Boolean = false,
    val lastPracticeTrigger: PracticeTriggerEvent? = null,
)

sealed interface OnboardingAction {
    data object RequestOverlayPermission : OnboardingAction

    data object RequestNotificationPermission : OnboardingAction

    data object RequestBatteryExemption : OnboardingAction

    data object OpenAppBatterySettings : OnboardingAction

    data object RequestContactsPermission : OnboardingAction

    data object RequestAllFilesPermission : OnboardingAction

    data class TogglePracticeMode(
        val enabled: Boolean,
    ) : OnboardingAction

    data object SimulatePracticeTrigger : OnboardingAction

    data class OpenDontKillMyApp(
        val url: String,
    ) : OnboardingAction

    data object FinishOnboarding : OnboardingAction
}

interface DeviceReadinessReader {
    val manufacturer: String

    fun readPermissionStatus(): PermissionStatus
}

class AndroidDeviceReadinessReader(
    context: Context,
) : DeviceReadinessReader {
    private val appContext: Context = context.applicationContext ?: context

    override val manufacturer: String
        get() = Build.MANUFACTURER ?: ""

    override fun readPermissionStatus(): PermissionStatus {
        val overlay = Settings.canDrawOverlays(appContext)
        val notification =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        val powerManager = appContext.getSystemService(PowerManager::class.java)
        val battery = powerManager?.isIgnoringBatteryOptimizations(appContext.packageName) == true
        val contacts =
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.READ_CONTACTS,
            ) == PackageManager.PERMISSION_GRANTED
        val allFiles =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Environment.isExternalStorageManager()
            } else {
                ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                ) == PackageManager.PERMISSION_GRANTED
            }
        val appOps = appContext.getSystemService(AppOpsManager::class.java)
        val mode =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps?.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    appContext.packageName,
                )
            } else {
                @Suppress("DEPRECATION")
                appOps?.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    appContext.packageName,
                )
            }
        val usageAccess = mode == AppOpsManager.MODE_ALLOWED
        return PermissionStatus(
            hasOverlayPermission = overlay,
            hasNotificationPermission = notification,
            isIgnoringBatteryOptimizations = battery,
            hasContactsPermission = contacts,
            hasAllFilesPermission = allFiles,
            hasUsageAccessPermission = usageAccess,
        )
    }
}
