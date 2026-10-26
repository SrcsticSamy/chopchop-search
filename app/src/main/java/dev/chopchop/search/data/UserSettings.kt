package dev.chopchop.search.data

/**
 * Physical motion gestures supported for hands-free overlay launch.
 *
 * FE Analogy: Similar to custom keyboard shortcut triggers or hardware event enum.
 */
enum class GestureType(
    val label: String,
    val description: String,
) {
    DOUBLE_CHOP("Double Chop", "Two downward chops along the vertical axis"),
    DOUBLE_WRIST_TWIST("Double Wrist Twist", "Two rapid axial rotations of the wrist"),
}

/**
 * Tunable gesture sensitivity thresholds.
 */
enum class GestureSensitivity(
    val label: String,
    val thresholdValue: Float,
) {
    LOW("Low", 16.0f),
    MEDIUM("Medium", 11.5f),
    HIGH("High", 8.0f),
    ;

    val thresholdMS2: Float get() = thresholdValue

    val thresholdRadS: Float
        get() =
            when (this) {
                LOW -> 8.5f
                MEDIUM -> 6.5f
                HIGH -> 4.8f
            }
}

/**
 * Search categories that can be toggled independently.
 */
enum class SearchCategory(
    val label: String,
) {
    APPS("Apps"),
    CONTACTS("Contacts"),
    FILES("Files"),
}

/**
 * Display theme preferences.
 */
enum class ThemeMode(
    val label: String,
) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
}

/**
 * Immutable user preferences representation.
 *
 * FE Analogy: Equivalent to an immutable Redux state slice or Zustand store state.
 */
data class UserSettings(
    val selectedGesture: GestureType = GestureType.DOUBLE_CHOP,
    val sensitivity: GestureSensitivity = GestureSensitivity.MEDIUM,
    val enabledCategories: Set<SearchCategory> =
        setOf(
            SearchCategory.APPS,
            SearchCategory.CONTACTS,
            SearchCategory.FILES,
        ),
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
)
