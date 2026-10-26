package dev.chopchop.search.search

import android.graphics.drawable.Drawable

/**
 * Immutable representation of an installed, launchable application.
 *
 * FE Analogy: Equivalent to a search index entry or route item in a client-side command palette.
 *
 * @param label Human-readable name of the application (e.g., "Camera").
 * @param packageName Unique Android application package name (e.g., "com.google.android.GoogleCamera").
 * @param className Fully-qualified component class name of the launchable main activity.
 * @param icon Cached drawable icon for immediate rendering in Compose.
 */
data class AppItem(
    val label: String,
    val packageName: String,
    val className: String,
    val icon: Drawable? = null,
)
