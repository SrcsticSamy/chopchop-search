package dev.chopchop.search.search

/**
 * Immutable representation of an installed, launchable application.
 *
 * @param label Human-readable name of the application (e.g., "Camera").
 * @param packageName Unique Android application package name (e.g., "com.google.android.GoogleCamera").
 * @param className Fully-qualified component class name of the launchable main activity.
 */
data class AppItem(
    val label: String,
    val packageName: String,
    val className: String,
) {
    val lowercaseLabel: String = label.lowercase()

    internal val preparedLabel: PreparedTarget by lazy(LazyThreadSafetyMode.PUBLICATION) {
        PreparedTarget.from(label)
    }
}
