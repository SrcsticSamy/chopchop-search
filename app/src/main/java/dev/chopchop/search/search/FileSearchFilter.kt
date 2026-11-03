package dev.chopchop.search.search

/**
 * Pure Kotlin search filter ranking [FileItem] entries by query.
 *
 * Uses a fast first pass (exact/prefix and contiguous substring) to avoid running
 * O(N*M) Damerau-Levenshtein allocations across hundreds of files on every keystroke,
 * falling back to full [FuzzyMatcher.rank] only when fast matches return fewer than 3 hits.
 */
object FileSearchFilter {
    private fun isFileWordDelimiter(c: Char): Boolean = c.isWhitespace() || c == '-' || c == '_' || c == '.'

    internal fun hasWordPrefix(
        candidate: String,
        prefix: String,
    ): Boolean {
        if (prefix.isEmpty() || candidate.isEmpty()) return false
        for (i in 0 until prefix.length) {
            if (isFileWordDelimiter(prefix[i])) return false
        }
        for (i in candidate.indices) {
            if (!isFileWordDelimiter(candidate[i]) && (i == 0 || isFileWordDelimiter(candidate[i - 1]))) {
                if (candidate.startsWith(prefix, i, ignoreCase = true)) {
                    return true
                }
            }
        }
        return false
    }

    fun rank(
        files: List<FileItem>,
        query: String,
        maxResults: Int = SearchConstants.MAX_SEARCH_FILES,
    ): List<FuzzyMatchResult<FileItem>> {
        val pq = FuzzyMatcher.PreparedQuery(query)
        return rankPrepared(files, pq, maxResults)
    }

    internal fun rankPrepared(
        files: List<FileItem>,
        pq: FuzzyMatcher.PreparedQuery,
        maxResults: Int = SearchConstants.MAX_SEARCH_FILES,
    ): List<FuzzyMatchResult<FileItem>> {
        val q = pq.trimmed
        if (q.isEmpty() || files.isEmpty()) return emptyList()

        val fastMatches = mutableListOf<FuzzyMatchResult<FileItem>>()
        for (file in files) {
            val name = file.displayName
            if (name.isBlank()) continue

            var matchedTier: MatchTier? = null
            var bonus = 0

            if (name.equals(q, ignoreCase = true)) {
                matchedTier = MatchTier.EXACT_OR_PREFIX
                bonus = 500
            } else if (name.startsWith(q, ignoreCase = true)) {
                matchedTier = MatchTier.EXACT_OR_PREFIX
                bonus = ((q.length.toDouble() / name.length.coerceAtLeast(1)) * 400).toInt()
            } else if (hasWordPrefix(name, q)) {
                matchedTier = MatchTier.EXACT_OR_PREFIX
                bonus = ((q.length.toDouble() / name.length.coerceAtLeast(1)) * 300).toInt()
            } else {
                if (q.length >= 2) {
                    val acronyms = FuzzyMatcher.extractAcronyms(name)
                    var anyMatch = false
                    var hasExact = false
                    for (acronym in acronyms) {
                        if (acronym.startsWith(q, ignoreCase = true)) {
                            anyMatch = true
                            if (acronym.equals(q, ignoreCase = true)) {
                                hasExact = true
                                break
                            }
                        }
                    }
                    if (anyMatch) {
                        matchedTier = MatchTier.ACRONYM
                        bonus = if (hasExact) 300 else 150
                    }
                }
                if (matchedTier == null && name.contains(q, ignoreCase = true)) {
                    val idx = name.indexOf(q, ignoreCase = true).coerceAtMost(200)
                    matchedTier = MatchTier.SUBSEQUENCE
                    bonus = 300 - idx
                }
            }

            if (matchedTier != null) {
                fastMatches.add(
                    FuzzyMatchResult(
                        item = file,
                        tier = matchedTier,
                        score = matchedTier.baseScore + bonus,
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

        return FuzzyMatcher.rankPrepared(
            items = files,
            pq = pq,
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
