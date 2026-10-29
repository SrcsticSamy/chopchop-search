package dev.chopchop.search.search

/**
 * Global search sizing and layout constants for the ChopChop overlay.
 *
 * FE Analogy: Sizing constants used for pagination, virtualization caps, or autocomplete limits.
 */
object SearchConstants {
    /** Maximum number of quick-launch app icons displayed in zero-state. */
    const val MAX_ZERO_STATE_APPS = 4

    /** Maximum number of app search results displayed in expanded state. */
    const val MAX_SEARCH_APPS = 8

    /** Maximum number of contact search results displayed in expanded state. */
    const val MAX_SEARCH_CONTACTS = 5

    /** Maximum number of file search results displayed in expanded state. */
    const val MAX_SEARCH_FILES = 8

    /** Maximum number of file search results displayed after tapping "Load more / Search all files". */
    const val MAX_DEEP_SEARCH_FILES = 25

    /** Maximum number of system settings search results displayed in expanded state. */
    const val MAX_SEARCH_SETTINGS = 5
}
