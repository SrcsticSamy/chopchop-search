package dev.chopchop.search.search

import dev.chopchop.search.data.UsageStats
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.min

private val WHITESPACE_REGEX = Regex("\\s+")

private fun isWordDelimiter(
    c: Char,
    treatDotAsDelimiter: Boolean = false,
): Boolean = c.isWhitespace() || c == '-' || c == '_' || (treatDotAsDelimiter && c == '.')

private fun isAcronymWordDelimiter(c: Char): Boolean = c.isWhitespace() || c == '-' || c == '_'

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
    if (!curr.isUpperCase()) return false
    if (prev.isLowerCase()) return true
    return prev.isUpperCase() && index + 1 < candidate.length && candidate[index + 1].isLowerCase()
}

private fun isWithinSingleWord(
    candidate: String,
    startIdx: Int,
    endIdx: Int,
    treatDotAsDelimiter: Boolean,
): Boolean {
    val safeEnd = minOf(endIdx, candidate.lastIndex)
    for (i in (startIdx + 1)..safeEnd) {
        if (isWordDelimiter(candidate[i], treatDotAsDelimiter)) {
            return false
        }
    }
    return true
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
    private const val MAX_TARGET_CACHE_ENTRIES = 2048

    private val targetCacheLock = Any()
    private val targetCache =
        object : LinkedHashMap<String, PreparedTarget>(256, 0.75f, true) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<String, PreparedTarget>?,
            ): Boolean = size > MAX_TARGET_CACHE_ENTRIES
        }

    internal class PreparedTarget(
        val original: String,
    ) {
        val lower: String = original.lowercase()
        val isAscii: Boolean = isAscii(original)
        val acronyms: Set<String>
        val acronymsLower: Array<String>
        val wordStartsDefault: IntArray
        val wordsLowerDefault: Array<String>
        val wordStartsWithDot: IntArray
        val wordsLowerWithDot: Array<String>
        val cleanLower: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
            buildString(lower.length) {
                for (i in 0 until lower.length) {
                    val c = lower[i]
                    if (c.isLetterOrDigit()) append(c)
                }
            }
        }

        init {
            acronyms = computeAcronyms(original)
            acronymsLower =
                if (acronyms.isEmpty()) {
                    emptyArray()
                } else {
                    acronyms.map { it.lowercase() }.distinct().toTypedArray()
                }

            val defaultSplit = computeWordStartsAndWords(original, lower, treatDotAsDelimiter = false)
            wordStartsDefault = defaultSplit.first
            wordsLowerDefault = defaultSplit.second

            if (original.indexOf('.') >= 0) {
                val dotSplit = computeWordStartsAndWords(original, lower, treatDotAsDelimiter = true)
                wordStartsWithDot = dotSplit.first
                wordsLowerWithDot = dotSplit.second
            } else {
                wordStartsWithDot = wordStartsDefault
                wordsLowerWithDot = wordsLowerDefault
            }
        }

        fun wordStarts(treatDotAsDelimiter: Boolean): IntArray =
            if (treatDotAsDelimiter) wordStartsWithDot else wordStartsDefault

        fun wordsLower(treatDotAsDelimiter: Boolean): Array<String> =
            if (treatDotAsDelimiter) wordsLowerWithDot else wordsLowerDefault
    }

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

    internal fun getPreparedTarget(candidate: String): PreparedTarget {
        synchronized(targetCacheLock) {
            targetCache[candidate]?.let { return it }
        }
        val prepared = PreparedTarget(candidate)
        synchronized(targetCacheLock) {
            targetCache[candidate]?.let { return it }
            targetCache[candidate] = prepared
        }
        return prepared
    }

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
        usage: UsageStats = UsageStats(),
        nowMillis: Long = System.currentTimeMillis(),
        fastPassOnly: Boolean = false,
        treatDotAsDelimiter: Boolean = false,
    ): FuzzyMatchResult<String>? {
        val q = pq.trimmed
        if (q.isEmpty() || candidate.isBlank()) return null

        val target = getPreparedTarget(candidate)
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
            val subseqBonus = matchSubsequencePrepared(target, pq, treatDotAsDelimiter)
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
                if (isTypoEligible(pq.lower, target.lower, maxAllowedDistance)) {
                    val dist =
                        damerauLevenshteinLowerInternal(
                            aLower = pq.lower,
                            bLower = target.lower,
                            maxLimit = maxAllowedDistance,
                            bothAscii = pq.isAscii && target.isAscii,
                        )
                    if (dist < minDistance) {
                        minDistance = dist
                    }
                }

                val wordsLower = target.wordsLower(treatDotAsDelimiter)
                for (wordLower in wordsLower) {
                    if (isTypoEligible(pq.lower, wordLower, maxAllowedDistance)) {
                        val dist =
                            damerauLevenshteinLowerInternal(
                                aLower = pq.lower,
                                bLower = wordLower,
                                maxLimit = maxAllowedDistance,
                                bothAscii = pq.isAscii && target.isAscii,
                            )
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
        if (!fastPassOnly && tier == null) {
            val multiBonus = matchMultiTokenPrepared(target, pq)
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

    private fun isTypoEligible(
        qLower: String,
        candLower: String,
        maxAllowedDistance: Int,
    ): Boolean {
        if (candLower.isEmpty() || abs(candLower.length - qLower.length) > maxAllowedDistance) {
            return false
        }
        if (candLower[0] == qLower[0]) return true
        return qLower.length >= 2 &&
            candLower.length >= 2 &&
            qLower[0] == candLower[1] &&
            qLower[1] == candLower[0]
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

    internal fun extractAcronyms(candidate: String): Set<String> = getPreparedTarget(candidate).acronyms

    private fun computeAcronyms(candidate: String): Set<String> {
        if (candidate.isBlank()) return emptySet()
        val acronyms = mutableSetOf<String>()

        val wordInitials = StringBuilder()
        val upperChars = StringBuilder()
        val camelChars = StringBuilder()

        for (i in candidate.indices) {
            val c = candidate[i]
            if (!isAcronymWordDelimiter(c) && (i == 0 || isAcronymWordDelimiter(candidate[i - 1]))) {
                wordInitials.append(c)
            }
            if (c.isUpperCase()) {
                upperChars.append(c)
            }
            if (c.isLetterOrDigit()) {
                if (i == 0 || !candidate[i - 1].isLetterOrDigit()) {
                    camelChars.append(c)
                } else if (c.isUpperCase() && candidate[i - 1].isLowerCase()) {
                    camelChars.append(c)
                }
            }
        }

        if (wordInitials.isNotEmpty()) acronyms.add(wordInitials.toString())
        if (upperChars.isNotEmpty()) acronyms.add(upperChars.toString())
        if (camelChars.isNotEmpty()) acronyms.add(camelChars.toString())
        return acronyms
    }

    private fun computeWordStartsAndWords(
        candidate: String,
        lower: String,
        treatDotAsDelimiter: Boolean,
    ): Pair<IntArray, Array<String>> {
        val starts = ArrayList<Int>(4)
        val words = ArrayList<String>(6)

        var delimStart = -1
        for (i in 0..candidate.length) {
            val isEnd = i == candidate.length || isWordDelimiter(candidate[i], treatDotAsDelimiter)
            if (isEnd) {
                if (delimStart != -1) {
                    val delimToken = lower.substring(delimStart, i)
                    if (delimStart > 0 || i < candidate.length) {
                        words.add(delimToken)
                    }

                    // Record word starts (delimiter + CamelCase) and CamelCase subwords
                    var camelStart = delimStart
                    for (j in delimStart until i) {
                        if (j == delimStart || isWordBoundary(candidate, j, treatDotAsDelimiter)) {
                            starts.add(j)
                            if (j > camelStart) {
                                words.add(lower.substring(camelStart, j))
                                camelStart = j
                            }
                        }
                    }
                    if (camelStart > delimStart && camelStart < i) {
                        words.add(lower.substring(camelStart, i))
                    }
                    delimStart = -1
                }
            } else if (delimStart == -1) {
                delimStart = i
            }
        }

        return starts.toIntArray() to words.distinct().toTypedArray()
    }

    internal fun matchSubsequence(
        candidate: String,
        query: String,
        treatDotAsDelimiter: Boolean = false,
    ): Int? {
        if (query.length < 2) return null
        return matchSubsequenceInternal(
            target = getPreparedTarget(candidate),
            qLower = query.lowercase(),
            qLen = query.length,
            treatDotAsDelimiter = treatDotAsDelimiter,
        )
    }

    internal fun matchSubsequence(
        candidate: String,
        pq: PreparedQuery,
        treatDotAsDelimiter: Boolean = false,
    ): Int? = matchSubsequencePrepared(getPreparedTarget(candidate), pq, treatDotAsDelimiter)

    private fun matchSubsequencePrepared(
        target: PreparedTarget,
        pq: PreparedQuery,
        treatDotAsDelimiter: Boolean,
    ): Int? {
        if (pq.lower.length < 2) return null
        return matchSubsequenceInternal(
            target = target,
            qLower = pq.lower,
            qLen = pq.lower.length,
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

    private fun isAcceptableSubsequenceSpan(
        candidate: String,
        indices: IntArray,
        qLen: Int,
        gaps: Int,
        treatDotAsDelimiter: Boolean,
    ): Boolean {
        if (gaps < 0) return false
        if (gaps <= 1) return true
        if (isWordBoundaryJump(candidate, indices, qLen, treatDotAsDelimiter) && gaps <= qLen * 3) {
            return true
        }
        return qLen >= 3 &&
            gaps <= qLen &&
            isWordBoundary(candidate, indices[0], treatDotAsDelimiter) &&
            isWithinSingleWord(candidate, indices[0], indices[qLen - 1], treatDotAsDelimiter)
    }

    private fun matchSubsequenceInternal(
        target: PreparedTarget,
        qLower: String,
        qLen: Int,
        treatDotAsDelimiter: Boolean = false,
    ): Int? {
        val candidate = target.original
        val candLower = target.lower
        val candLen = candLower.length
        if (candLen < qLen) return null

        val fwdIndices = IntArray(qLen)
        var candIdx = 0
        var qIdx = 0
        while (candIdx < candLen && qIdx < qLen) {
            if (candLower[candIdx] == qLower[qIdx]) {
                fwdIndices[qIdx] = candIdx
                qIdx++
            }
            candIdx++
        }
        if (qIdx != qLen) return null

        val bwdIndices = IntArray(qLen)
        var bCandIdx = fwdIndices[qLen - 1]
        var bQIdx = qLen - 1
        while (bCandIdx >= 0 && bQIdx >= 0) {
            if (candLower[bCandIdx] == qLower[bQIdx]) {
                bwdIndices[bQIdx] = bCandIdx
                bQIdx--
            }
            bCandIdx--
        }

        val fwdGaps = (fwdIndices[qLen - 1] - fwdIndices[0] + 1) - qLen
        val fwdValid = isAcceptableSubsequenceSpan(candidate, fwdIndices, qLen, fwdGaps, treatDotAsDelimiter)

        val bwdGaps = (bwdIndices[qLen - 1] - bwdIndices[0] + 1) - qLen
        val bwdValid = isAcceptableSubsequenceSpan(candidate, bwdIndices, qLen, bwdGaps, treatDotAsDelimiter)

        val bestGaps =
            when {
                fwdValid && bwdValid -> minOf(fwdGaps, bwdGaps)
                fwdValid -> fwdGaps
                bwdValid -> bwdGaps
                else -> null
            }

        return bestGaps?.let { (200 - it * 15).coerceAtLeast(0) }
    }

    internal fun damerauLevenshtein(
        s1: String,
        s2: String,
        maxLimit: Int = Int.MAX_VALUE,
    ): Int =
        damerauLevenshteinLowerInternal(
            aLower = s1.lowercase(),
            bLower = s2.lowercase(),
            maxLimit = maxLimit,
            bothAscii = isAscii(s1) && isAscii(s2),
        )

    internal fun damerauLevenshtein(
        pq: PreparedQuery,
        s2: String,
        maxLimit: Int = Int.MAX_VALUE,
    ): Int =
        damerauLevenshteinLowerInternal(
            aLower = pq.lower,
            bLower = s2.lowercase(),
            maxLimit = maxLimit,
            bothAscii = pq.isAscii && isAscii(s2),
        )

    internal fun damerauLevenshteinLower(
        aLower: String,
        s2: String,
        maxLimit: Int = Int.MAX_VALUE,
    ): Int =
        damerauLevenshteinLowerInternal(
            aLower = aLower,
            bLower = s2.lowercase(),
            maxLimit = maxLimit,
            bothAscii = isAscii(aLower) && isAscii(s2),
        )

    private fun damerauLevenshteinLowerInternal(
        aLower: String,
        bLower: String,
        maxLimit: Int,
        bothAscii: Boolean,
    ): Int {
        val n = aLower.length
        val m = bLower.length
        if (abs(n - m) > maxLimit) return maxLimit + 1
        if (n == 0) return m
        if (m == 0) return n
        if (!bothAscii && aLower == bLower) return 0

        var prevPrev = IntArray(m + 1)
        var prev = IntArray(m + 1) { it }
        var curr = IntArray(m + 1)

        for (i in 1..n) {
            curr[0] = i
            var minRowValue = i
            val aChar = aLower[i - 1]
            val aPrevChar = if (i > 1) aLower[i - 2] else '\u0000'

            for (j in 1..m) {
                val bChar = bLower[j - 1]
                val cost = if (aChar == bChar) 0 else 1
                var cell =
                    minOf(
                        prev[j] + 1,
                        curr[j - 1] + 1,
                        prev[j - 1] + cost,
                    )
                if (i > 1 && j > 1 && aChar == bLower[j - 2] && aPrevChar == bChar) {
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
