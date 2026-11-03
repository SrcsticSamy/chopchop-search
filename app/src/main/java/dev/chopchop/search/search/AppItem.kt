package dev.chopchop.search.search

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap

/**
 * Immutable representation of an installed, launchable application.
 *
 * @param label Human-readable name of the application (e.g., "Camera").
 * @param packageName Unique Android application package name (e.g., "com.google.android.GoogleCamera").
 * @param className Fully-qualified component class name of the launchable main activity.
 * @param icon Cached drawable icon for immediate rendering in Compose.
 */
@Immutable
data class AppItem(
    val label: String,
    val packageName: String,
    val className: String,
    val icon: ImageBitmap? = null,
) {
    val lowercaseLabel: String = label.lowercase()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AppItem) return false
        return label == other.label &&
            packageName == other.packageName &&
            className == other.className
    }

    override fun hashCode(): Int {
        var result = label.hashCode()
        result = 31 * result + packageName.hashCode()
        result = 31 * result + className.hashCode()
        return result
    }
}
