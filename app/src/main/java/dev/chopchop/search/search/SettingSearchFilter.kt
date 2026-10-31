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
        val q = query.trim()
        if (q.isEmpty() || settings.isEmpty()) return emptyList()

        val results = mutableListOf<FuzzyMatchResult<SettingItem>>()

        for (setting in settings) {
            val titleMatch = FuzzyMatcher.match(setting.title, q)
            val summaryMatch = setting.summary?.let { FuzzyMatcher.match(it, q) }

            var bestKeywordScore = -1
            var bestKeywordTier: MatchTier? = null
            for (keyword in setting.keywords) {
                val km = FuzzyMatcher.match(keyword, q)
                if (km != null && km.score > bestKeywordScore) {
                    bestKeywordScore = km.score
                    bestKeywordTier = km.tier
                }
            }

            var bestScore = -1
            var bestTier: MatchTier? = null

            // Title match bonus (+200) to prioritize direct title hits over synonyms
            if (titleMatch != null) {
                val titleScore = titleMatch.score + 200
                if (titleScore > bestScore) {
                    bestScore = titleScore
                    bestTier = titleMatch.tier
                }
            }

            if (bestKeywordTier != null && bestKeywordScore > bestScore) {
                bestScore = bestKeywordScore
                bestTier = bestKeywordTier
            }

            if (summaryMatch != null && summaryMatch.score > bestScore) {
                bestScore = summaryMatch.score
                bestTier = summaryMatch.tier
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
