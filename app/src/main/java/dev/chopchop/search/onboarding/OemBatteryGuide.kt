package dev.chopchop.search.onboarding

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
) {
    val requiredGranted: Boolean
        get() = hasOverlayPermission && hasNotificationPermission

    val allGranted: Boolean
        get() = requiredGranted && isIgnoringBatteryOptimizations && hasContactsPermission && hasAllFilesPermission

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
