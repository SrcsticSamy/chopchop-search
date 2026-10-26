package dev.chopchop.search.search

/**
 * Pure Kotlin search filter ranking [FileItem] entries by query.
 */
object FileSearchFilter {
    fun filter(
        files: List<FileItem>,
        query: String,
        maxResults: Int = SearchConstants.MAX_SEARCH_FILES,
    ): List<FileItem> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()

        return FuzzyMatcher
            .rank(
                items = files,
                query = q,
                labelSelector = { it.displayName },
                maxResults = maxResults,
            ).map { it.item }
    }
}
