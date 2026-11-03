package dev.chopchop.search.search

object AppSearchFilter {
    fun rank(
        apps: List<AppItem>,
        query: String,
        appUsage: Map<String, UsageStats> = emptyMap(),
        maxResults: Int = SearchConstants.MAX_SEARCH_APPS,
    ): List<FuzzyMatchResult<AppItem>> {
        val pq = FuzzyMatcher.PreparedQuery(query)
        return rankPrepared(apps, pq, appUsage, maxResults)
    }

    internal fun rankPrepared(
        apps: List<AppItem>,
        pq: FuzzyMatcher.PreparedQuery,
        appUsage: Map<String, UsageStats> = emptyMap(),
        maxResults: Int = SearchConstants.MAX_SEARCH_APPS,
    ): List<FuzzyMatchResult<AppItem>> {
        if (pq.trimmed.isEmpty()) return emptyList()
        return FuzzyMatcher.rankPrepared(
            items = apps,
            pq = pq,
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
