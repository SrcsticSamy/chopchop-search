package dev.chopchop.search.search

/**
 * Global search sizing and layout constants for the ChopChop overlay.
 */
object SearchConstants {
    /** Maximum number of quick-launch app icons displayed in zero-state. */
    const val MAX_ZERO_STATE_APPS = 4

    /** Default unbounded cap value for all category filters. */
    const val UNBOUNDED = Int.MAX_VALUE

    /** Unbounded search caps (formerly 5-8 item limits). */
    const val MAX_SEARCH_APPS = UNBOUNDED
    const val MAX_SEARCH_CONTACTS = UNBOUNDED
    const val MAX_SEARCH_FILES = UNBOUNDED
    const val MAX_SEARCH_SETTINGS = UNBOUNDED

    /** Maximum number of file search results queried from MediaStore/storage on deep search. */
    const val MAX_DEEP_SEARCH_FILES = 25
}
