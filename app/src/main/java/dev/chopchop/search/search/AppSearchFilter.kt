package dev.chopchop.search.search

object AppSearchFilter {
    fun filter(
        apps: List<AppItem>,
        query: String,
        maxResults: Int = SearchConstants.MAX_SEARCH_APPS,
    ): List<AppItem> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        return FuzzyMatcher
            .rank(
                items = apps,
                query = q,
                labelSelector = { it.label },
                maxResults = maxResults,
            ).map { it.item }
    }

    fun findTopHit(
        apps: List<AppItem>,
        query: String,
    ): AppItem? {
        val q = query.trim()
        if (q.isEmpty()) return null
        val ranked =
            FuzzyMatcher.rank(
                items = apps,
                query = q,
                labelSelector = { it.label },
                maxResults = 2,
            )
        if (ranked.isEmpty()) return null
        val top = ranked[0]
        if (top.tier == MatchTier.EXACT_OR_PREFIX || top.tier == MatchTier.ACRONYM) {
            return top.item
        }
        val secondScore = ranked.getOrNull(1)?.score ?: 0
        if (top.score - secondScore >= 2000) {
            return top.item
        }
        return null
    }
}
