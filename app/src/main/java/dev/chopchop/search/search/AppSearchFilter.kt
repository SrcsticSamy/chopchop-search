package dev.chopchop.search.search

/**
 * Basic search filtering logic for Milestone 2.
 *
 * Ranks prefix matches ahead of substring matches, populates the top hit with the first
 * prefix candidate, and caps results at [SearchConstants.MAX_SEARCH_APPS].
 *
 * FE Analogy: Client-side autocomplete filter function (e.g., custom useMemo filter
 * over an array of items).
 */
object AppSearchFilter {
    /**
     * Filters a list of [AppItem]s by query string.
     *
     * @param apps The complete list of installed applications.
     * @param query The user's input search query.
     * @param maxResults Maximum results to return (defaults to [SearchConstants.MAX_SEARCH_APPS]).
     * @return Ordered list with prefix matches first, followed by substring matches.
     */
    fun filter(
        apps: List<AppItem>,
        query: String,
        maxResults: Int = SearchConstants.MAX_SEARCH_APPS,
    ): List<AppItem> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()

        val prefixMatches = mutableListOf<AppItem>()
        val substringMatches = mutableListOf<AppItem>()

        for (app in apps) {
            val label = app.label
            if (label.startsWith(trimmed, ignoreCase = true)) {
                prefixMatches.add(app)
            } else if (label.contains(trimmed, ignoreCase = true)) {
                substringMatches.add(app)
            }
        }

        return (prefixMatches + substringMatches).take(maxResults)
    }

    /**
     * Finds the primary candidate for the search query.
     * In M2, this is strictly the first prefix match when query is non-blank.
     *
     * @param apps The complete list of installed applications.
     * @param query The user's input search query.
     * @return The first prefix match candidate, or null if none match or query is blank.
     */
    fun findTopHit(
        apps: List<AppItem>,
        query: String,
    ): AppItem? {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return null

        return apps.firstOrNull { it.label.startsWith(trimmed, ignoreCase = true) }
    }
}
