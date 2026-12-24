package dev.chopchop.search.search

import android.content.Intent
import android.provider.Settings

/**
 * Immutable domain model representing a searchable system settings deep-link.
 *
 * @param id Unique identifier (action string or component flat name).
 * @param title Human-readable setting title (e.g., "Wi-Fi", "Bluetooth", "Display").
 * @param summary Optional subtitle or breadcrumb path (e.g., "Network & internet").
 * @param intentAction Standard AOSP Settings action (e.g., Settings.ACTION_WIFI_SETTINGS).
 * @param packageName Optional explicit component package name (for sub-settings).
 * @param className Optional explicit component class name (for exported sub-activities).
 * @param keywords List of searchable synonyms and keywords (e.g., "hotspot", "tethering", "dns", "glyph").
 * @param isExported True if the activity is explicitly exported or a standard public action.
 */
data class SettingItem(
    val id: String,
    val title: String,
    val summary: String? = null,
    val intentAction: String? = null,
    val packageName: String? = null,
    val className: String? = null,
    val keywords: List<String> = emptyList(),
    val isExported: Boolean = true,
) {
    /**
     * Builds an explicit or implicit [Intent] configured to launch this setting screen.
     */
    fun createIntent(): Intent {
        val pkg = packageName
        val cls = className
        val intent =
            when {
                !pkg.isNullOrBlank() && !cls.isNullOrBlank() -> {
                    Intent().apply {
                        if (!intentAction.isNullOrBlank()) {
                            action = intentAction
                        }
                        runCatching { setClassName(pkg, cls) }
                    }
                }
                !intentAction.isNullOrBlank() -> {
                    Intent(intentAction)
                }
                else -> {
                    Intent(Settings.ACTION_SETTINGS)
                }
            }
        runCatching {
            intent.addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP,
            )
        }
        return intent
    }

    internal val preparedTitle: PreparedTarget by lazy(LazyThreadSafetyMode.PUBLICATION) {
        PreparedTarget.from(title)
    }

    internal val preparedSummary: PreparedTarget? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        summary?.let(PreparedTarget::from)
    }

    internal val preparedKeywords: List<PreparedTarget> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        keywords.map(PreparedTarget::from)
    }
}
