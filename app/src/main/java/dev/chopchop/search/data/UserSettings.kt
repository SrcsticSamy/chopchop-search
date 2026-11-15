package dev.chopchop.search.data

enum class GestureType(
    val label: String,
    val description: String,
) {
    DOUBLE_CHOP("Double Chop", "Two sharp downward chops to open search"),
    DOUBLE_WRIST_TWIST("Double Wrist Twist", "Two quick wrist twists to open search"),
}

enum class GestureSensitivity(
    val label: String,
    val threshold: Float,
) {
    LOW("Firm", 16.0f),
    MEDIUM("Standard", 11.5f),
    HIGH("Gentle", 8.0f),
    ;

    val thresholdMS2: Float
        get() = threshold

    val thresholdRadS: Float
        get() =
            when (this) {
                LOW -> 8.5f
                MEDIUM -> 6.5f
                HIGH -> 4.8f
            }
}

enum class SearchCategory(
    val label: String,
) {
    APPS("Apps"),
    SETTINGS("Settings"),
    CONTACTS("Contacts"),
    FILES("Files"),
}

enum class ThemeMode(
    val label: String,
) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
}

data class UsageStats(
    val launchCount: Int = 0,
    val lastLaunchedAtMillis: Long = 0L,
)

data class UserSettings(
    val selectedGesture: GestureType = GestureType.DOUBLE_CHOP,
    val sensitivity: GestureSensitivity = GestureSensitivity.MEDIUM,
    val enabledCategories: Set<SearchCategory> =
        setOf(
            SearchCategory.APPS,
            SearchCategory.SETTINGS,
            SearchCategory.CONTACTS,
            SearchCategory.FILES,
        ),
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val hasCompletedOnboarding: Boolean = false,
    val hiddenApps: Set<String> = emptySet(),
)
