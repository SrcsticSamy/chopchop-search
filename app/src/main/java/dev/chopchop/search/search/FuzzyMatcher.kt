package dev.chopchop.search.search

import dev.chopchop.search.data.UsageStats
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

internal data class FuzzyMatchResult<T>(
    val item: T,
    val tier: MatchTier,
    val score: Int,
)

internal typealias PreparedQuery = FuzzyMatcher.PreparedQuery

internal val EMPTY_USAGE_STATS = UsageStats(0, 0L)

private const val MAX_FREQUENCY_BOOST = 1_000
private const val FREQUENCY_BOOST_SCALE = 150.0
private const val RECENCY_BONUS = 400
private const val RECENCY_WINDOW_MS = 48L * 3600_000L

internal fun computeUsageBoost(
    usage: UsageStats,
    nowMillis: Long,
): Int {
    val frequencyBoost =
        min(
            MAX_FREQUENCY_BOOST,
            (log2(1.0 + usage.launchCount.coerceAtLeast(0)) * FREQUENCY_BOOST_SCALE).toInt(),
        )
    val recencyBonus =
        if (
            usage.lastLaunchedAtMillis > 0L &&
            (nowMillis - usage.lastLaunchedAtMillis) in 0L..RECENCY_WINDOW_MS
        ) {
            RECENCY_BONUS
        } else {
            0
        }
    return frequencyBoost + recencyBonus
}

internal object FuzzyMatcher {
    internal const val EXACT_MATCH_BONUS = 500
    internal val MAX_BASE_MATCH_SCORE = MatchTier.EXACT_OR_PREFIX.baseScore + EXACT_MATCH_BONUS

    internal class PreparedQuery(
        val rawQuery: String,
    ) {
        val trimmed: String = rawQuery.trim()
        val lower: String = trimmed.lowercase()
        val maxAllowedDistance: Int =
            when {
                trimmed.length < 4 -> 0
                trimmed.length in 4..7 -> 1
                else -> 2
            }
        val multiTokensLower: List<String>
        val multiTokensClean: List<String>
        val isAscii: Boolean

        init {
            isAscii = isAscii(lower)

            val tokens =
                if (trimmed.isEmpty()) {
                    emptyList()
                } else {
                    trimmed.split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
                }
            if (tokens.size >= 2) {
                multiTokensLower = tokens.map { it.lowercase() }
                multiTokensClean = tokens.map { it.filter { c -> c.isLetterOrDigit() }.lowercase() }
            } else {
                multiTokensLower = emptyList()
                multiTokensClean = emptyList()
            }
        }
    }

    internal fun getPreparedTarget(candidate: String): PreparedTarget = PreparedTargetCache.get(candidate)

    internal fun hasWordPrefix(
        candidate: String,
        prefix: String,
        treatDotAsDelimiter: Boolean = false,
    ): Boolean {
        if (prefix.isBlank() || candidate.isEmpty()) return false
        return hasWordPrefixPrepared(getPreparedTarget(candidate), prefix, treatDotAsDelimiter)
    }

    private fun hasWordPrefixPrepared(
        target: PreparedTarget,
        prefix: String,
        treatDotAsDelimiter: Boolean,
    ): Boolean {
        if (prefix.isBlank() || target.original.isEmpty()) return false
        val starts = target.wordStarts(treatDotAsDelimiter)
        for (idx in starts) {
            if (target.original.startsWith(prefix, idx, ignoreCase = true)) {
                return true
            }
        }
        return false
    }

    internal fun matchPrepared(
        candidate: String,
        pq: PreparedQuery,
        usage: UsageStats = EMPTY_USAGE_STATS,
        nowMillis: Long = System.currentTimeMillis(),
        fastPassOnly: Boolean = false,
        treatDotAsDelimiter: Boolean = false,
    ): FuzzyMatchResult<String>? {
        val q = pq.trimmed
        if (q.isEmpty() || candidate.isBlank()) return null
        return matchPreparedTarget(
            target = getPreparedTarget(candidate),
            pq = pq,
            usage = usage,
            nowMillis = nowMillis,
            fastPassOnly = fastPassOnly,
            treatDotAsDelimiter = treatDotAsDelimiter,
        )
    }

    internal fun matchPreparedTarget(
        target: PreparedTarget,
        pq: PreparedQuery,
        usage: UsageStats = EMPTY_USAGE_STATS,
        nowMillis: Long = System.currentTimeMillis(),
        fastPassOnly: Boolean = false,
        treatDotAsDelimiter: Boolean = false,
    ): FuzzyMatchResult<String>? {
        val q = pq.trimmed
        val candidate = target.original
        if (q.isEmpty() || candidate.isBlank()) return null

        var tier: MatchTier? = null
        var matchQualityBonus = 0

        // Tier 1: EXACT_OR_PREFIX
        if (candidate.equals(q, ignoreCase = true)) {
            tier = MatchTier.EXACT_OR_PREFIX
            matchQualityBonus = EXACT_MATCH_BONUS
        } else if (candidate.startsWith(q, ignoreCase = true)) {
            tier = MatchTier.EXACT_OR_PREFIX
            matchQualityBonus = ((q.length.toDouble() / candidate.length.coerceAtLeast(1)) * 400).toInt()
        } else if (hasWordPrefixPrepared(target, q, treatDotAsDelimiter)) {
            // Word-start prefix (e.g. "chr" -> "Google Chrome", "tube" -> "YouTube")
            tier = MatchTier.EXACT_OR_PREFIX
            matchQualityBonus = ((q.length.toDouble() / candidate.length.coerceAtLeast(1)) * 300).toInt()
        }

        // Tier 2: ACRONYM
        if (tier == null && q.length >= 2) {
            var anyMatch = false
            var hasExact = false
            for (acronymLower in target.acronymsLower) {
                if (acronymLower.startsWith(pq.lower)) {
                    anyMatch = true
                    if (acronymLower == pq.lower) {
                        hasExact = true
                        break
                    }
                }
            }
            if (anyMatch) {
                tier = MatchTier.ACRONYM
                matchQualityBonus = if (hasExact) 300 else 150
            }
        }

        // Tier 3A: SUBSEQUENCE (Contiguous Substring) — gated to >= 2 chars to reject 1-char mid-word noise
        if (tier == null && q.length >= 2) {
            val idx = target.lower.indexOf(pq.lower)
            if (idx >= 0) {
                tier = MatchTier.SUBSEQUENCE
                matchQualityBonus = 300 - idx.coerceAtMost(200)
            }
        }

        // Tier 3B: SUBSEQUENCE (Non-contiguous character subsequence)
        if (!fastPassOnly && tier == null && q.length >= 2) {
            val subseqBonus = SubsequenceMatcher.matchPrepared(target, pq, treatDotAsDelimiter)
            if (subseqBonus != null) {
                tier = MatchTier.SUBSEQUENCE
                matchQualityBonus = subseqBonus
            }
        }

        // Tier 4: TYPO_LEVENSHTEIN
        if (!fastPassOnly && tier == null) {
            val minDistance = bestTypoDistance(target, pq, treatDotAsDelimiter)
            if (minDistance in 1..pq.maxAllowedDistance) {
                tier = MatchTier.TYPO_LEVENSHTEIN
                matchQualityBonus = -500 * minDistance
            }
        }

        // Tier 5: MULTI_TOKEN
        if (!fastPassOnly && tier == null) {
            val multiBonus = matchMultiTokenPrepared(target, pq)
            if (multiBonus != null) {
                tier = MatchTier.MULTI_TOKEN
                matchQualityBonus = multiBonus
            }
        }

        if (tier == null) return null

        val totalScore = tier.baseScore + matchQualityBonus + computeUsageBoost(usage, nowMillis)
        return FuzzyMatchResult(
            item = candidate,
            tier = tier,
            score = totalScore,
        )
    }

    private fun bestTypoDistance(
        target: PreparedTarget,
        pq: PreparedQuery,
        treatDotAsDelimiter: Boolean,
    ): Int {
        val maxAllowedDistance = pq.maxAllowedDistance
        if (maxAllowedDistance <= 0) return Int.MAX_VALUE

        var minDistance = Int.MAX_VALUE
        val bothAscii = pq.isAscii && target.isAscii

        if (DamerauLevenshtein.isTypoEligible(pq.lower, target.lower, maxAllowedDistance)) {
            val dist = DamerauLevenshtein.distanceLowerInternal(pq.lower, target.lower, maxAllowedDistance, bothAscii)
            if (dist < minDistance) {
                minDistance = dist
            }
        }

        for (wordLower in target.wordsLower(treatDotAsDelimiter)) {
            if (DamerauLevenshtein.isTypoEligible(pq.lower, wordLower, maxAllowedDistance)) {
                val dist = DamerauLevenshtein.distanceLowerInternal(pq.lower, wordLower, maxAllowedDistance, bothAscii)
                if (dist < minDistance) {
                    minDistance = dist
                }
            }
        }

        return minDistance
    }

    fun match(
        candidate: String,
        query: String,
        usage: UsageStats = EMPTY_USAGE_STATS,
        nowMillis: Long = System.currentTimeMillis(),
        fastPassOnly: Boolean = false,
        treatDotAsDelimiter: Boolean = false,
    ): FuzzyMatchResult<String>? =
        matchPrepared(
            candidate = candidate,
            pq = PreparedQuery(query),
            usage = usage,
            nowMillis = nowMillis,
            fastPassOnly = fastPassOnly,
            treatDotAsDelimiter = treatDotAsDelimiter,
        )

    fun <T> rank(
        items: List<T>,
        query: String,
        labelSelector: (T) -> String,
        usageSelector: (T) -> UsageStats = { EMPTY_USAGE_STATS },
        nowMillis: Long = System.currentTimeMillis(),
        maxResults: Int = Int.MAX_VALUE,
        fastPassOnly: Boolean = false,
        treatDotAsDelimiter: Boolean = false,
    ): List<FuzzyMatchResult<T>> =
        rankPrepared(
            items = items,
            pq = PreparedQuery(query),
            labelSelector = labelSelector,
            usageSelector = usageSelector,
            nowMillis = nowMillis,
            maxResults = maxResults,
            fastPassOnly = fastPassOnly,
            treatDotAsDelimiter = treatDotAsDelimiter,
        )

    internal fun <T> rankPrepared(
        items: List<T>,
        pq: PreparedQuery,
        labelSelector: (T) -> String,
        usageSelector: (T) -> UsageStats = { EMPTY_USAGE_STATS },
        nowMillis: Long = System.currentTimeMillis(),
        maxResults: Int = Int.MAX_VALUE,
        fastPassOnly: Boolean = false,
        treatDotAsDelimiter: Boolean = false,
        targetSelector: ((T) -> PreparedTarget)? = null,
    ): List<FuzzyMatchResult<T>> {
        if (pq.trimmed.isEmpty()) return emptyList()

        val candidates = ArrayList<RankedCandidate<T>>(items.size)
        for (item in items) {
            val label = labelSelector(item)
            val usage = usageSelector(item)
            val matchResult =
                if (targetSelector != null) {
                    matchPreparedTarget(
                        target = targetSelector(item),
                        pq = pq,
                        usage = usage,
                        nowMillis = nowMillis,
                        fastPassOnly = fastPassOnly,
                        treatDotAsDelimiter = treatDotAsDelimiter,
                    )
                } else {
                    matchPrepared(
                        candidate = label,
                        pq = pq,
                        usage = usage,
                        nowMillis = nowMillis,
                        fastPassOnly = fastPassOnly,
                        treatDotAsDelimiter = treatDotAsDelimiter,
                    )
                }
            if (matchResult != null) {
                candidates.add(
                    RankedCandidate(
                        item = item,
                        label = label,
                        tier = matchResult.tier,
                        score = matchResult.score,
                    ),
                )
            }
        }

        candidates.sortWith(
            compareByDescending<RankedCandidate<T>> { it.score }
                .thenBy { it.label },
        )

        val limit = minOf(candidates.size, maxResults)
        val finalResults = ArrayList<FuzzyMatchResult<T>>(limit)
        for (i in 0 until limit) {
            val c = candidates[i]
            finalResults.add(FuzzyMatchResult(item = c.item, tier = c.tier, score = c.score))
        }
        return finalResults
    }

    private class RankedCandidate<T>(
        val item: T,
        val label: String,
        val tier: MatchTier,
        val score: Int,
    )

    internal fun extractAcronyms(candidate: String): Set<String> = getPreparedTarget(candidate).acronyms

    internal fun matchSubsequence(
        candidate: String,
        query: String,
        treatDotAsDelimiter: Boolean = false,
    ): Int? = SubsequenceMatcher.match(getPreparedTarget(candidate), query, treatDotAsDelimiter)

    internal fun matchSubsequence(
        candidate: String,
        pq: PreparedQuery,
        treatDotAsDelimiter: Boolean = false,
    ): Int? = SubsequenceMatcher.matchPrepared(getPreparedTarget(candidate), pq, treatDotAsDelimiter)

    internal fun damerauLevenshtein(
        s1: String,
        s2: String,
        maxLimit: Int = Int.MAX_VALUE,
    ): Int = DamerauLevenshtein.distance(s1, s2, maxLimit)

    internal fun damerauLevenshtein(
        pq: PreparedQuery,
        s2: String,
        maxLimit: Int = Int.MAX_VALUE,
    ): Int = DamerauLevenshtein.distance(pq, s2, maxLimit)

    internal fun damerauLevenshteinLower(
        aLower: String,
        s2: String,
        maxLimit: Int = Int.MAX_VALUE,
    ): Int = DamerauLevenshtein.distanceLower(aLower, s2, maxLimit)

    internal fun matchMultiToken(
        candidate: String,
        query: String,
    ): Int? = matchMultiTokenPrepared(getPreparedTarget(candidate), PreparedQuery(query))

    internal fun matchMultiToken(
        candidate: String,
        pq: PreparedQuery,
    ): Int? = matchMultiTokenPrepared(getPreparedTarget(candidate), pq)

    private fun matchMultiTokenPrepared(
        target: PreparedTarget,
        pq: PreparedQuery,
    ): Int? {
        val tokensLower = pq.multiTokensLower
        val tokensClean = pq.multiTokensClean
        if (tokensLower.size < 2) return null

        val candLower = target.lower
        for (i in tokensLower.indices) {
            val tokenLower = tokensLower[i]
            val tokenClean = tokensClean[i]
            val matches =
                candLower.contains(tokenLower) ||
                    (tokenClean.isNotEmpty() && target.cleanLower.contains(tokenClean))
            if (!matches) return null
        }

        return (tokensLower.size * 50).coerceAtMost(300)
    }
}
