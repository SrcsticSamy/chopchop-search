package dev.chopchop.search.search

internal object SubsequenceMatcher {
    private const val MIN_QUERY_LENGTH = 2
    private const val MAX_WORD_BOUNDARY_GAP_MULTIPLIER = 3
    private const val MIN_SINGLE_WORD_QUERY_LENGTH = 3
    private const val BASE_BONUS = 200
    private const val GAP_PENALTY = 15

    fun matchPrepared(
        target: PreparedTarget,
        pq: FuzzyMatcher.PreparedQuery,
        treatDotAsDelimiter: Boolean,
    ): Int? {
        if (pq.lower.length < MIN_QUERY_LENGTH) return null
        return matchInternal(
            target = target,
            qLower = pq.lower,
            qLen = pq.lower.length,
            treatDotAsDelimiter = treatDotAsDelimiter,
        )
    }

    fun match(
        target: PreparedTarget,
        query: String,
        treatDotAsDelimiter: Boolean = false,
    ): Int? {
        if (query.length < MIN_QUERY_LENGTH) return null
        return matchInternal(
            target = target,
            qLower = query.lowercase(),
            qLen = query.length,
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
        if (isWordBoundaryJump(candidate, indices, qLen, treatDotAsDelimiter) && gaps <= qLen * MAX_WORD_BOUNDARY_GAP_MULTIPLIER) {
            return true
        }
        return qLen >= MIN_SINGLE_WORD_QUERY_LENGTH &&
            gaps <= qLen &&
            isWordBoundary(candidate, indices[0], treatDotAsDelimiter) &&
            isWithinSingleWord(candidate, indices[0], indices[qLen - 1], treatDotAsDelimiter)
    }

    private fun matchInternal(
        target: PreparedTarget,
        qLower: String,
        qLen: Int,
        treatDotAsDelimiter: Boolean,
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

        return bestGaps?.let { (BASE_BONUS - it * GAP_PENALTY).coerceAtLeast(0) }
    }
}
