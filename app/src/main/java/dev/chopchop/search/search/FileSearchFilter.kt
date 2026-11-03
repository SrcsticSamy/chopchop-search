package dev.chopchop.search.search

/**
 * Pure Kotlin search filter ranking [FileItem] entries by query.
 *
 * Uses a fast first pass (exact/prefix and contiguous substring) to avoid running
 * O(N*M) Damerau-Levenshtein allocations across hundreds of files on every keystroke,
 * falling back to full [FuzzyMatcher.rank] only when fast matches return fewer than 3 hits.
 */
private val WORD_DELIMITERS = Regex("[\\s\\-_.]+")

object FileSearchFilter {
    fun rank(
        files: List<FileItem>,
        query: String,
        maxResults: Int = SearchConstants.MAX_SEARCH_FILES,
    ): List<FuzzyMatchResult<FileItem>> {
        val q = query.trim()
        if (q.isEmpty() || files.isEmpty()) return emptyList()

        val fastMatches = mutableListOf<FuzzyMatchResult<FileItem>>()
        for (file in files) {
            val name = file.displayName
            if (name.isBlank()) continue
            val tierAndBonus: Pair<MatchTier, Int>? =
                when {
                    name.equals(q, ignoreCase = true) -> MatchTier.EXACT_OR_PREFIX to 500
                    name.startsWith(q, ignoreCase = true) -> {
                        val bonus = ((q.length.toDouble() / name.length.coerceAtLeast(1)) * 400).toInt()
                        MatchTier.EXACT_OR_PREFIX to bonus
                    }
                    name.split(WORD_DELIMITERS).any { it.isNotEmpty() && it.startsWith(q, ignoreCase = true) } -> {
                        val bonus = ((q.length.toDouble() / name.length.coerceAtLeast(1)) * 300).toInt()
                        MatchTier.EXACT_OR_PREFIX to bonus
                    }
                    else -> {
                        val matchingAcronyms =
                            if (q.length >= 2) {
                                FuzzyMatcher.extractAcronyms(name).filter { it.startsWith(q, ignoreCase = true) }
                            } else {
                                emptyList()
                            }
                        when {
                            matchingAcronyms.isNotEmpty() -> {
                                val hasExact = matchingAcronyms.any { it.equals(q, ignoreCase = true) }
                                MatchTier.ACRONYM to (if (hasExact) 300 else 150)
                            }
                            name.contains(q, ignoreCase = true) -> {
                                val idx = name.indexOf(q, ignoreCase = true).coerceAtMost(200)
                                MatchTier.SUBSEQUENCE to (300 - idx)
                            }
                            else -> null
                        }
                    }
                }

            if (tierAndBonus != null) {
                fastMatches.add(
                    FuzzyMatchResult(
                        item = file,
                        tier = tierAndBonus.first,
                        score = tierAndBonus.first.baseScore + tierAndBonus.second,
                    ),
                )
            }
        }

        if (fastMatches.size >= 3 || q.length < 4) {
            return fastMatches
                .sortedWith(
                    compareByDescending<FuzzyMatchResult<FileItem>> { it.score }
                        .thenBy { it.item.displayName },
                ).take(maxResults)
        }

        return FuzzyMatcher.rank(
            items = files,
            query = q,
            labelSelector = { it.displayName },
            maxResults = maxResults,
        )
    }

    fun filter(
        files: List<FileItem>,
        query: String,
        maxResults: Int = SearchConstants.MAX_SEARCH_FILES,
    ): List<FileItem> = rank(files, query, maxResults).map { it.item }
}
