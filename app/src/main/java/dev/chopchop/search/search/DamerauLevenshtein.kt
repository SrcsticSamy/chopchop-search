package dev.chopchop.search.search

import kotlin.math.abs

internal object DamerauLevenshtein {
    fun isTypoEligible(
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

    fun distance(
        s1: String,
        s2: String,
        maxLimit: Int = Int.MAX_VALUE,
    ): Int =
        distanceLowerInternal(
            aLower = s1.lowercase(),
            bLower = s2.lowercase(),
            maxLimit = maxLimit,
            bothAscii = isAscii(s1) && isAscii(s2),
        )

    fun distance(
        pq: PreparedQuery,
        s2: String,
        maxLimit: Int = Int.MAX_VALUE,
    ): Int =
        distanceLowerInternal(
            aLower = pq.lower,
            bLower = s2.lowercase(),
            maxLimit = maxLimit,
            bothAscii = pq.isAscii && isAscii(s2),
        )

    fun distanceLower(
        aLower: String,
        s2: String,
        maxLimit: Int = Int.MAX_VALUE,
    ): Int =
        distanceLowerInternal(
            aLower = aLower,
            bLower = s2.lowercase(),
            maxLimit = maxLimit,
            bothAscii = isAscii(aLower) && isAscii(s2),
        )

    fun distanceLowerInternal(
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
}
