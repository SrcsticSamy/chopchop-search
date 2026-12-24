package dev.chopchop.search.data

import androidx.annotation.StringRes
import dev.chopchop.search.R

enum class GestureType(
    val label: String,
    val description: String,
    @StringRes val labelRes: Int,
    @StringRes val shortLabelRes: Int,
    @StringRes val descriptionRes: Int,
) {
    DOUBLE_CHOP(
        label = "Double Chop",
        description = "Two sharp downward chops to open search",
        labelRes = R.string.gesture_double_chop_label,
        shortLabelRes = R.string.gesture_double_chop_label,
        descriptionRes = R.string.gesture_double_chop_desc,
    ),
    DOUBLE_WRIST_TWIST(
        label = "Double Wrist Twist",
        description = "Two quick wrist twists to open search",
        labelRes = R.string.gesture_wrist_twist_full_label,
        shortLabelRes = R.string.gesture_wrist_twist_short_label,
        descriptionRes = R.string.gesture_wrist_twist_desc,
    ),
}

enum class GestureSensitivity(
    val label: String,
    @StringRes val labelRes: Int,
    val threshold: Float,
) {
    LOW("Firm", R.string.sensitivity_low_label, 16.0f),
    MEDIUM("Standard", R.string.sensitivity_medium_label, 11.5f),
    HIGH("Gentle", R.string.sensitivity_high_label, 8.0f),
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
    @StringRes val labelRes: Int,
) {
    APPS("Apps", R.string.category_apps),
    SETTINGS("Settings", R.string.category_settings),
    CONTACTS("Contacts", R.string.category_contacts),
    FILES("Files", R.string.category_files),
}

enum class ThemeMode(
    val label: String,
    @StringRes val labelRes: Int,
) {
    SYSTEM("System", R.string.theme_system),
    LIGHT("Light", R.string.theme_light),
    DARK("Dark", R.string.theme_dark),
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
