package dev.chopchop.search.search

/**
 * Pure Kotlin search filter ranking [SettingItem] entries by query.
 *
 * Evaluates setting title, summary, and keywords/synonyms using [FuzzyMatcher].
 */
object SettingSearchFilter {
    fun rank(
        settings: List<SettingItem>,
        query: String,
        maxResults: Int = SearchConstants.MAX_SEARCH_SETTINGS,
    ): List<FuzzyMatchResult<SettingItem>> {
        val pq = FuzzyMatcher.PreparedQuery(query)
        return rankPrepared(settings, pq, maxResults)
    }

    internal fun rankPrepared(
        settings: List<SettingItem>,
        pq: FuzzyMatcher.PreparedQuery,
        maxResults: Int = SearchConstants.MAX_SEARCH_SETTINGS,
    ): List<FuzzyMatchResult<SettingItem>> {
        if (pq.trimmed.isEmpty() || settings.isEmpty()) return emptyList()

        val results = mutableListOf<FuzzyMatchResult<SettingItem>>()

        for (setting in settings) {
            val titleMatch = FuzzyMatcher.matchPrepared(setting.title, pq)
            var bestScore = -1
            var bestTier: MatchTier? = null

            // Title match bonus (+200) to prioritize direct title hits over synonyms
            if (titleMatch != null) {
                bestScore = titleMatch.score + 200
                bestTier = titleMatch.tier
            }

            // Max possible score for any match with default UsageStats is 15_500 (exact match).
            // If bestScore is already >= 15_500, no keyword or summary match can strictly exceed it.
            if (bestScore < 15_500) {
                var bestKeywordScore = -1
                var bestKeywordTier: MatchTier? = null
                for (keyword in setting.keywords) {
                    val km = FuzzyMatcher.matchPrepared(keyword, pq)
                    if (km != null && km.score > bestKeywordScore) {
                        bestKeywordScore = km.score
                        bestKeywordTier = km.tier
                    }
                }

                if (bestKeywordTier != null && bestKeywordScore > bestScore) {
                    bestScore = bestKeywordScore
                    bestTier = bestKeywordTier
                }

                if (bestScore < 15_500 && setting.summary != null) {
                    val summaryMatch = FuzzyMatcher.matchPrepared(setting.summary, pq)
                    if (summaryMatch != null && summaryMatch.score > bestScore) {
                        bestScore = summaryMatch.score
                        bestTier = summaryMatch.tier
                    }
                }
            }

            if (bestTier != null && bestScore > 0) {
                results.add(
                    FuzzyMatchResult(
                        item = setting,
                        tier = bestTier,
                        score = bestScore,
                    ),
                )
            }
        }

        return results
            .sortedWith(
                compareByDescending<FuzzyMatchResult<SettingItem>> { it.score }
                    .thenBy { it.item.title },
            ).take(maxResults)
    }

    fun filter(
        settings: List<SettingItem>,
        query: String,
        maxResults: Int = SearchConstants.MAX_SEARCH_SETTINGS,
    ): List<SettingItem> = rank(settings, query, maxResults).map { it.item }
}
