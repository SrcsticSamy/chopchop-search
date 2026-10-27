package dev.chopchop.search.search

object AppSearchFilter {
    fun rank(
        apps: List<AppItem>,
        query: String,
        appUsage: Map<String, UsageStats> = emptyMap(),
        maxResults: Int = SearchConstants.MAX_SEARCH_APPS,
    ): List<FuzzyMatchResult<AppItem>> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        return FuzzyMatcher.rank(
            items = apps,
            query = q,
            labelSelector = { it.label },
            usageSelector = { appUsage[it.packageName] ?: UsageStats() },
            maxResults = maxResults,
        )
    }

    fun findTopHitFromRanked(ranked: List<FuzzyMatchResult<AppItem>>): AppItem? {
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

    fun filter(
        apps: List<AppItem>,
        query: String,
        appUsage: Map<String, UsageStats> = emptyMap(),
        maxResults: Int = SearchConstants.MAX_SEARCH_APPS,
    ): List<AppItem> = rank(apps, query, appUsage, maxResults).map { it.item }

    fun findTopHit(
        apps: List<AppItem>,
        query: String,
        appUsage: Map<String, UsageStats> = emptyMap(),
    ): AppItem? {
        val ranked = rank(apps, query, appUsage, maxResults = 2)
        return findTopHitFromRanked(ranked)
    }
}
