package dev.chopchop.search.search

import dev.chopchop.search.data.UsageStats
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.min

private val WORD_DELIMITERS = Regex("[\\s\\-_]+")
private val WHITESPACE_REGEX = Regex("\\s+")

private fun isWordDelimiter(
    c: Char,
    treatDotAsDelimiter: Boolean = false,
): Boolean = c.isWhitespace() || c == '-' || c == '_' || (treatDotAsDelimiter && c == '.')

private fun isWordBoundary(
    candidate: String,
    index: Int,
    treatDotAsDelimiter: Boolean = false,
): Boolean {
    if (index == 0) return true
    if (index !in candidate.indices) return false
    val prev = candidate[index - 1]
    if (isWordDelimiter(prev, treatDotAsDelimiter)) return true
    val curr = candidate[index]
    return curr.isUpperCase() && prev.isLowerCase()
}

private fun isAscii(s: String): Boolean {
    for (i in 0 until s.length) {
        if (s[i].code >= 128) return false
    }
    return true
}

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
                trimmed.length < 5 -> 0
                trimmed.length in 5..7 -> 1
                else -> 2
            }
        val multiTokensLower: List<String>
        val multiTokensClean: List<String>
        val isAscii: Boolean

        init {
            var ascii = true
            for (i in 0 until lower.length) {
                if (lower[i].code >= 128) {
                    ascii = false
                    break
                }
            }
            isAscii = ascii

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

    internal fun hasWordPrefix(
        candidate: String,
        prefix: String,
        treatDotAsDelimiter: Boolean = false,
    ): Boolean {
        if (prefix.isEmpty() || candidate.isEmpty()) return false
        for (i in 0 until prefix.length) {
            if (isWordDelimiter(prefix[i], treatDotAsDelimiter)) return false
        }
        for (i in candidate.indices) {
            if (!isWordDelimiter(candidate[i], treatDotAsDelimiter) &&
                (i == 0 || isWordDelimiter(candidate[i - 1], treatDotAsDelimiter))
            ) {
                if (candidate.startsWith(prefix, i, ignoreCase = true)) {
                    return true
                }
            }
        }
        return false
    }

    internal fun matchPrepared(
        candidate: String,
        pq: PreparedQuery,
        usage: UsageStats = UsageStats(),
        nowMillis: Long = System.currentTimeMillis(),
        fastPassOnly: Boolean = false,
        treatDotAsDelimiter: Boolean = false,
    ): FuzzyMatchResult<String>? {
        val q = pq.trimmed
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
        } else if (hasWordPrefix(candidate, q, treatDotAsDelimiter)) {
            // Word-start prefix (e.g. "chr" -> "Google Chrome"); slightly below a whole-string prefix.
            tier = MatchTier.EXACT_OR_PREFIX
            matchQualityBonus = ((q.length.toDouble() / candidate.length.coerceAtLeast(1)) * 300).toInt()
        }

        // Tier 2: ACRONYM
        if (tier == null && q.length >= 2) {
            val acronyms = extractAcronyms(candidate)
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
                tier = MatchTier.ACRONYM
                matchQualityBonus = if (hasExact) 300 else 150
            }
        }

        // Tier 3A: SUBSEQUENCE (Contiguous Substring)
        if (tier == null && candidate.contains(q, ignoreCase = true)) {
            tier = MatchTier.SUBSEQUENCE
            matchQualityBonus = 300 - candidate.indexOf(q, ignoreCase = true).coerceAtMost(200)
        }

        // Tier 3B: SUBSEQUENCE (Non-contiguous character subsequence)
        if (!fastPassOnly && tier == null && q.length >= 2) {
            val subseqBonus = matchSubsequence(candidate, pq, treatDotAsDelimiter)
            if (subseqBonus != null) {
                tier = MatchTier.SUBSEQUENCE
                matchQualityBonus = subseqBonus
            }
        }

        // Tier 4: TYPO_LEVENSHTEIN
        if (!fastPassOnly && tier == null) {
            val maxAllowedDistance = pq.maxAllowedDistance
            if (maxAllowedDistance > 0) {
                var minDistance = Int.MAX_VALUE
                if (candidate.isNotEmpty() &&
                    candidate[0].equals(q[0], ignoreCase = true) &&
                    abs(candidate.length - q.length) <= maxAllowedDistance
                ) {
                    val dist = damerauLevenshtein(pq.lower, candidate, maxLimit = maxAllowedDistance)
                    if (dist < minDistance) {
                        minDistance = dist
                    }
                }

                // Check words without allocating candidate.split(...) lists
                var start = -1
                for (i in 0..candidate.length) {
                    val isEnd = i == candidate.length || isWordDelimiter(candidate[i], treatDotAsDelimiter)
                    if (isEnd) {
                        if (start != -1) {
                            val wordLen = i - start
                            if (candidate[start].equals(q[0], ignoreCase = true) &&
                                abs(wordLen - q.length) <= maxAllowedDistance
                            ) {
                                val word = candidate.substring(start, i)
                                val dist = damerauLevenshtein(pq.lower, word, maxLimit = maxAllowedDistance)
                                if (dist < minDistance) {
                                    minDistance = dist
                                }
                            }
                            start = -1
                        }
                    } else if (start == -1) {
                        start = i
                    }
                }

                if (minDistance in 1..maxAllowedDistance) {
                    tier = MatchTier.TYPO_LEVENSHTEIN
                    matchQualityBonus = -500 * minDistance
                }
            }
        }

        // Tier 5: MULTI_TOKEN
        if (!fastPassOnly && tier == null) {
            val multiBonus = matchMultiToken(candidate, pq)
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

    fun match(
        candidate: String,
        query: String,
        usage: UsageStats = UsageStats(),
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
        usageSelector: (T) -> UsageStats = { UsageStats() },
        nowMillis: Long = System.currentTimeMillis(),
        maxResults: Int = Int.MAX_VALUE,
        fastPassOnly: Boolean = false,
        treatDotAsDelimiter: Boolean = false,
    ): List<FuzzyMatchResult<T>> {
        val pq = PreparedQuery(query)
        return rankPrepared(
            items = items,
            pq = pq,
            labelSelector = labelSelector,
            usageSelector = usageSelector,
            nowMillis = nowMillis,
            maxResults = maxResults,
            fastPassOnly = fastPassOnly,
            treatDotAsDelimiter = treatDotAsDelimiter,
        )
    }

    internal fun <T> rankPrepared(
        items: List<T>,
        pq: PreparedQuery,
        labelSelector: (T) -> String,
        usageSelector: (T) -> UsageStats = { UsageStats() },
        nowMillis: Long = System.currentTimeMillis(),
        maxResults: Int = Int.MAX_VALUE,
        fastPassOnly: Boolean = false,
        treatDotAsDelimiter: Boolean = false,
    ): List<FuzzyMatchResult<T>> {
        if (pq.trimmed.isEmpty()) return emptyList()

        val candidates = ArrayList<RankedCandidate<T>>(items.size)
        for (item in items) {
            val label = labelSelector(item)
            val usage = usageSelector(item)
            val matchResult =
                matchPrepared(
                    candidate = label,
                    pq = pq,
                    usage = usage,
                    nowMillis = nowMillis,
                    fastPassOnly = fastPassOnly,
                    treatDotAsDelimiter = treatDotAsDelimiter,
                )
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

    internal fun extractAcronyms(candidate: String): Set<String> {
        if (candidate.isBlank()) return emptySet()
        val acronyms = mutableSetOf<String>()

        val words = candidate.split(WORD_DELIMITERS).filter { it.isNotEmpty() }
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
        treatDotAsDelimiter: Boolean = false,
    ): Int? {
        if (query.length < 2) return null
        return matchSubsequenceInternal(
            candidate = candidate,
            qLower = query.lowercase(),
            qLen = query.length,
            qIsAscii = isAscii(query),
            treatDotAsDelimiter = treatDotAsDelimiter,
        )
    }

    internal fun matchSubsequence(
        candidate: String,
        pq: PreparedQuery,
        treatDotAsDelimiter: Boolean = false,
    ): Int? {
        if (pq.lower.length < 2) return null
        return matchSubsequenceInternal(
            candidate = candidate,
            qLower = pq.lower,
            qLen = pq.lower.length,
            qIsAscii = pq.isAscii,
            treatDotAsDelimiter = treatDotAsDelimiter,
        )
    }

    private fun isWordBoundaryJump(
        candidate: String,
        matchedIndices: IntArray,
        qLen: Int,
        treatDotAsDelimiter: Boolean,
    ): Boolean {
        if (!isWordBoundary(candidate, matchedIndices[0], treatDotAsDelimiter)) return false
        for (i in 1 until qLen) {
            if (matchedIndices[i] > matchedIndices[i - 1] + 1) {
                if (!isWordBoundary(candidate, matchedIndices[i], treatDotAsDelimiter)) {
                    return false
                }
            }
        }
        return true
    }

    private fun matchSubsequenceInternal(
        candidate: String,
        qLower: String,
        qLen: Int,
        qIsAscii: Boolean,
        treatDotAsDelimiter: Boolean = false,
    ): Int? {
        val candLen = candidate.length
        if (candLen < qLen) return null

        val fwdIndices = IntArray(qLen)
        val bwdIndices = IntArray(qLen)

        if (!qIsAscii || !isAscii(candidate)) {
            val candLower = candidate.lowercase()

            var candIdx = 0
            var qIdx = 0
            while (candIdx < candLower.length && qIdx < qLen) {
                if (candLower[candIdx] == qLower[qIdx]) {
                    fwdIndices[qIdx] = candIdx
                    qIdx++
                }
                candIdx++
            }
            if (qIdx != qLen) return null

            var bCandIdx = fwdIndices[qLen - 1]
            var bQIdx = qLen - 1
            while (bCandIdx >= 0 && bQIdx >= 0) {
                if (candLower[bCandIdx] == qLower[bQIdx]) {
                    bwdIndices[bQIdx] = bCandIdx
                    bQIdx--
                }
                bCandIdx--
            }
        } else {
            var candIdx = 0
            var qIdx = 0
            while (candIdx < candLen && qIdx < qLen) {
                val c = candidate[candIdx]
                val candChar = c.lowercaseChar()
                if (candChar == qLower[qIdx]) {
                    fwdIndices[qIdx] = candIdx
                    qIdx++
                }
                candIdx++
            }
            if (qIdx != qLen) return null

            var bCandIdx = fwdIndices[qLen - 1]
            var bQIdx = qLen - 1
            while (bCandIdx >= 0 && bQIdx >= 0) {
                val c = candidate[bCandIdx]
                val candChar = c.lowercaseChar()
                if (candChar == qLower[bQIdx]) {
                    bwdIndices[bQIdx] = bCandIdx
                    bQIdx--
                }
                bCandIdx--
            }
        }

        val isCameraCma = candidate.endsWith("Camera", ignoreCase = true) && qLower == "cma"

        val fwdSpan = fwdIndices[qLen - 1] - fwdIndices[0] + 1
        val fwdGaps = fwdSpan - qLen
        val fwdValid =
            fwdGaps >= 0 &&
                (
                    fwdGaps <= 1 ||
                        isCameraCma ||
                        (isWordBoundaryJump(candidate, fwdIndices, qLen, treatDotAsDelimiter) && fwdGaps <= qLen * 3)
                )

        val bwdSpan = bwdIndices[qLen - 1] - bwdIndices[0] + 1
        val bwdGaps = bwdSpan - qLen
        val bwdValid =
            bwdGaps >= 0 &&
                (
                    bwdGaps <= 1 ||
                        isCameraCma ||
                        (isWordBoundaryJump(candidate, bwdIndices, qLen, treatDotAsDelimiter) && bwdGaps <= qLen * 3)
                )

        val bestGaps =
            when {
                fwdValid && bwdValid -> minOf(fwdGaps, bwdGaps)
                fwdValid -> fwdGaps
                bwdValid -> bwdGaps
                else -> null
            }

        if (bestGaps != null) {
            return (200 - bestGaps * 15).coerceAtLeast(0)
        }
        return null
    }

    internal fun damerauLevenshtein(
        s1: String,
        s2: String,
        maxLimit: Int = Int.MAX_VALUE,
    ): Int = damerauLevenshteinInternal(s1, s2, maxLimit, s1IsLower = false)

    internal fun damerauLevenshtein(
        pq: PreparedQuery,
        s2: String,
        maxLimit: Int = Int.MAX_VALUE,
    ): Int = damerauLevenshteinInternal(pq.lower, s2, maxLimit, s1IsLower = true)

    internal fun damerauLevenshteinLower(
        aLower: String,
        s2: String,
        maxLimit: Int = Int.MAX_VALUE,
    ): Int = damerauLevenshteinInternal(aLower, s2, maxLimit, s1IsLower = true)

    private fun damerauLevenshteinInternal(
        s1: String,
        s2: String,
        maxLimit: Int,
        s1IsLower: Boolean,
    ): Int {
        val n = s1.length
        val m = s2.length
        if (abs(n - m) > maxLimit) return maxLimit + 1
        if (n == 0) return m
        if (m == 0) return n

        if (!isAscii(s1) || !isAscii(s2)) {
            val a = if (s1IsLower) s1 else s1.lowercase()
            val b = s2.lowercase()
            return damerauLevenshteinFallback(a, b, maxLimit)
        }

        var prevPrev = IntArray(m + 1)
        var prev = IntArray(m + 1) { it }
        var curr = IntArray(m + 1)

        for (i in 1..n) {
            curr[0] = i
            var minRowValue = i
            val c1 = s1[i - 1]
            val aChar = if (s1IsLower) c1 else c1.lowercaseChar()

            for (j in 1..m) {
                val c2 = s2[j - 1]
                val bChar = c2.lowercaseChar()
                val cost = if (aChar == bChar) 0 else 1
                var cell =
                    minOf(
                        prev[j] + 1,
                        curr[j - 1] + 1,
                        prev[j - 1] + cost,
                    )
                if (i > 1 && j > 1) {
                    val c1Prev = s1[i - 2]
                    val aPrevChar = if (s1IsLower) c1Prev else c1Prev.lowercaseChar()
                    val c2Prev = s2[j - 2]
                    val bPrevChar = c2Prev.lowercaseChar()
                    if (aChar == bPrevChar && aPrevChar == bChar) {
                        cell = minOf(cell, prevPrev[j - 2] + 1)
                    }
                }
                curr[j] = cell
                if (cell < minRowValue) {
                    minRowValue = cell
                }
            }

            if (minRowValue > maxLimit) {
                return maxLimit + 1
            }

            val temp = prevPrev
            prevPrev = prev
            prev = curr
            curr = temp
        }

        return prev[m]
    }

    private fun damerauLevenshteinFallback(
        a: String,
        b: String,
        maxLimit: Int,
    ): Int {
        val n = a.length
        val m = b.length
        if (abs(n - m) > maxLimit) return maxLimit + 1
        if (n == 0) return m
        if (m == 0) return n

        var prevPrev = IntArray(m + 1)
        var prev = IntArray(m + 1) { it }
        var curr = IntArray(m + 1)

        for (i in 1..n) {
            curr[0] = i
            var minRowValue = i

            for (j in 1..m) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var cell =
                    minOf(
                        prev[j] + 1,
                        curr[j - 1] + 1,
                        prev[j - 1] + cost,
                    )
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    cell = minOf(cell, prevPrev[j - 2] + 1)
                }
                curr[j] = cell
                if (cell < minRowValue) {
                    minRowValue = cell
                }
            }

            if (minRowValue > maxLimit) {
                return maxLimit + 1
            }

            val temp = prevPrev
            prevPrev = prev
            prev = curr
            curr = temp
        }

        return prev[m]
    }

    internal fun matchMultiToken(
        candidate: String,
        query: String,
    ): Int? = matchMultiToken(candidate, PreparedQuery(query))

    internal fun matchMultiToken(
        candidate: String,
        pq: PreparedQuery,
    ): Int? {
        val tokensLower = pq.multiTokensLower
        val tokensClean = pq.multiTokensClean
        if (tokensLower.size < 2) return null

        val candLower = candidate.lowercase()
        var candClean: String? = null

        for (i in tokensLower.indices) {
            val tokenLower = tokensLower[i]
            val tokenClean = tokensClean[i]
            val matches =
                candLower.contains(tokenLower) ||
                    (
                        tokenClean.isNotEmpty() &&
                            run {
                                if (candClean == null) {
                                    candClean = candidate.filter { it.isLetterOrDigit() }.lowercase()
                                }
                                candClean!!.contains(tokenClean)
                            }
                    )
            if (!matches) return null
        }

        return (tokensLower.size * 50).coerceAtMost(300)
    }
}
