package dev.chopchop.search.search

import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.min

enum class MatchTier(
    val baseScore: Int,
) {
    EXACT_OR_PREFIX(15_000),
    ACRONYM(12_000),
    SUBSEQUENCE(9_000),
    TYPO_LEVENSHTEIN(6_000),
    MULTI_TOKEN(3_000),
}

data class UsageStats(
    val launchCount: Int = 0,
    val lastLaunchedAtMillis: Long = 0L,
)

data class FuzzyMatchResult<T>(
    val item: T,
    val tier: MatchTier,
    val score: Int,
)

object FuzzyMatcher {
    fun match(
        candidate: String,
        query: String,
        usage: UsageStats = UsageStats(),
        nowMillis: Long = System.currentTimeMillis(),
    ): FuzzyMatchResult<String>? {
        val q = query.trim()
        if (q.isEmpty() || candidate.isBlank()) return null

        var tier: MatchTier? = null
        var matchQualityBonus = 0

        // Tier 1: EXACT_OR_PREFIX
        if (candidate.equals(q, ignoreCase = true)) {
            tier = MatchTier.EXACT_OR_PREFIX
            matchQualityBonus = 500
        } else if (candidate.startsWith(q, ignoreCase = true)) {
            tier = MatchTier.EXACT_OR_PREFIX
            matchQualityBonus = ((q.length.toDouble() / candidate.length.coerceAtLeast(1)) * 400).toInt()
        } else if (
            candidate
                .split(Regex("[\\s\\-_]+"))
                .any { it.isNotEmpty() && it.startsWith(q, ignoreCase = true) }
        ) {
            // Word-start prefix (e.g. "chr" -> "Google Chrome"); slightly below a whole-string prefix.
            tier = MatchTier.EXACT_OR_PREFIX
            matchQualityBonus = ((q.length.toDouble() / candidate.length.coerceAtLeast(1)) * 300).toInt()
        }

        // Tier 2: ACRONYM
        if (tier == null && q.length >= 2) {
            val acronyms = extractAcronyms(candidate)
            val matchingAcronyms = acronyms.filter { it.startsWith(q, ignoreCase = true) }
            if (matchingAcronyms.isNotEmpty()) {
                tier = MatchTier.ACRONYM
                val hasExact = matchingAcronyms.any { it.equals(q, ignoreCase = true) }
                matchQualityBonus = if (hasExact) 300 else 150
            }
        }

        // Tier 3A: SUBSEQUENCE (Contiguous Substring)
        if (tier == null && candidate.contains(q, ignoreCase = true)) {
            tier = MatchTier.SUBSEQUENCE
            matchQualityBonus = 300 - candidate.indexOf(q, ignoreCase = true).coerceAtMost(200)
        }

        // Tier 3B: SUBSEQUENCE (Non-contiguous character subsequence)
        if (tier == null && q.length >= 2) {
            val subseqBonus = matchSubsequence(candidate, q)
            if (subseqBonus != null) {
                tier = MatchTier.SUBSEQUENCE
                matchQualityBonus = subseqBonus
            }
        }

        // Tier 4: TYPO_LEVENSHTEIN
        if (tier == null) {
            val maxAllowedDistance =
                when {
                    q.length < 4 -> 0
                    q.length in 4..7 -> 1
                    else -> 2
                }
            if (maxAllowedDistance > 0) {
                val targets = mutableListOf<String>()
                targets.add(candidate)
                targets.addAll(candidate.split(Regex("[\\s\\-_]+")).filter { it.isNotEmpty() })

                var minDistance = Int.MAX_VALUE
                for (target in targets) {
                    if (abs(target.length - q.length) <= maxAllowedDistance) {
                        val dist = damerauLevenshtein(q, target, maxLimit = maxAllowedDistance)
                        if (dist < minDistance) {
                            minDistance = dist
                        }
                    }
                }
                if (minDistance in 1..maxAllowedDistance) {
                    tier = MatchTier.TYPO_LEVENSHTEIN
                    matchQualityBonus = -500 * minDistance
                }
            }
        }

        // Tier 5: MULTI_TOKEN
        if (tier == null) {
            val multiBonus = matchMultiToken(candidate, q)
            if (multiBonus != null) {
                tier = MatchTier.MULTI_TOKEN
                matchQualityBonus = multiBonus
            }
        }

        if (tier == null) return null

        val frequencyBoost =
            min(
                1000,
                (log2(1.0 + usage.launchCount.coerceAtLeast(0)) * 150.0).toInt(),
            )
        val recencyBonus =
            if (
                usage.lastLaunchedAtMillis > 0L &&
                (nowMillis - usage.lastLaunchedAtMillis) in 0L..(48L * 3600_000L)
            ) {
                400
            } else {
                0
            }
        val totalScore = tier.baseScore + matchQualityBonus + frequencyBoost + recencyBonus

        return FuzzyMatchResult(
            item = candidate,
            tier = tier,
            score = totalScore,
        )
    }

    fun <T> rank(
        items: List<T>,
        query: String,
        labelSelector: (T) -> String,
        usageSelector: (T) -> UsageStats = { UsageStats() },
        nowMillis: Long = System.currentTimeMillis(),
        maxResults: Int = Int.MAX_VALUE,
    ): List<FuzzyMatchResult<T>> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()

        val results = mutableListOf<FuzzyMatchResult<T>>()
        for (item in items) {
            val label = labelSelector(item)
            val usage = usageSelector(item)
            val matchResult = match(label, q, usage, nowMillis)
            if (matchResult != null) {
                results.add(FuzzyMatchResult(item = item, tier = matchResult.tier, score = matchResult.score))
            }
        }

        return results
            .sortedWith(
                compareByDescending<FuzzyMatchResult<T>> { it.score }
                    .thenBy { labelSelector(it.item) },
            ).take(maxResults)
    }

    internal fun extractAcronyms(candidate: String): Set<String> {
        if (candidate.isBlank()) return emptySet()
        val acronyms = mutableSetOf<String>()

        val words = candidate.split(Regex("[\\s\\-_]+")).filter { it.isNotEmpty() }
        if (words.isNotEmpty()) {
            val wordInitials = words.map { it.first() }.joinToString("")
            acronyms.add(wordInitials)
        }

        val upperChars = candidate.filter { it.isUpperCase() }
        if (upperChars.isNotEmpty()) {
            acronyms.add(upperChars)
        }

        val camelChars =
            buildString {
                for (i in candidate.indices) {
                    val c = candidate[i]
                    if (c.isLetterOrDigit()) {
                        if (i == 0 || !candidate[i - 1].isLetterOrDigit()) {
                            append(c)
                        } else if (c.isUpperCase() && candidate[i - 1].isLowerCase()) {
                            append(c)
                        }
                    }
                }
            }
        if (camelChars.isNotEmpty()) {
            acronyms.add(camelChars)
        }

        return acronyms
    }

    internal fun matchSubsequence(
        candidate: String,
        query: String,
    ): Int? {
        if (query.length < 2) return null
        val candLower = candidate.lowercase()
        val qLower = query.lowercase()

        var candIdx = 0
        var qIdx = 0
        var firstMatch = -1
        var lastMatch = -1
        while (candIdx < candLower.length && qIdx < qLower.length) {
            if (candLower[candIdx] == qLower[qIdx]) {
                if (firstMatch == -1) firstMatch = candIdx
                lastMatch = candIdx
                qIdx++
            }
            candIdx++
        }
        if (qIdx != qLower.length) return null

        var bCandIdx = lastMatch
        var bQIdx = qLower.length - 1
        while (bCandIdx >= 0 && bQIdx >= 0) {
            if (candLower[bCandIdx] == qLower[bQIdx]) {
                firstMatch = bCandIdx
                bQIdx--
            }
            bCandIdx--
        }

        val span = lastMatch - firstMatch + 1
        val gaps = span - query.length
        if (gaps <= query.length * 3) {
            return (200 - gaps * 15).coerceAtLeast(0)
        }
        return null
    }

    internal fun damerauLevenshtein(
        s1: String,
        s2: String,
        maxLimit: Int = Int.MAX_VALUE,
    ): Int {
        val a = s1.lowercase()
        val b = s2.lowercase()
        val n = a.length
        val m = b.length
        if (abs(n - m) > maxLimit) return maxLimit + 1

        val d = Array(n + 1) { IntArray(m + 1) }
        for (i in 0..n) d[i][0] = i
        for (j in 0..m) d[0][j] = j

        for (i in 1..n) {
            for (j in 1..m) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                d[i][j] =
                    minOf(
                        d[i - 1][j] + 1,
                        d[i][j - 1] + 1,
                        d[i - 1][j - 1] + cost,
                    )
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
                }
            }
        }
        return d[n][m]
    }

    internal fun matchMultiToken(
        candidate: String,
        query: String,
    ): Int? {
        val tokens = query.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.size < 2) return null

        val candLower = candidate.lowercase()
        val candClean = candidate.filter { it.isLetterOrDigit() }.lowercase()

        for (token in tokens) {
            val tokenLower = token.lowercase()
            val tokenClean = token.filter { it.isLetterOrDigit() }.lowercase()
            val matches =
                candLower.contains(tokenLower) ||
                    (tokenClean.isNotEmpty() && candClean.contains(tokenClean))
            if (!matches) return null
        }

        return (tokens.size * 50).coerceAtMost(300)
    }
}
