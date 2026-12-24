package dev.chopchop.search.search

internal val WHITESPACE_REGEX = Regex("\\s+")

internal fun isWordDelimiter(
    c: Char,
    treatDotAsDelimiter: Boolean = false,
): Boolean = c.isWhitespace() || c == '-' || c == '_' || (treatDotAsDelimiter && c == '.')

private fun isAcronymWordDelimiter(c: Char): Boolean = c.isWhitespace() || c == '-' || c == '_'

internal fun isWordBoundary(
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

internal fun isWithinSingleWord(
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

internal fun isAscii(s: String): Boolean {
    for (i in 0 until s.length) {
        if (s[i].code >= 128) return false
    }
    return true
}

internal object PreparedTargetCache {
    private const val INITIAL_CAPACITY = 256
    private const val LOAD_FACTOR = 0.75f
    private const val MAX_ENTRIES = 2048

    private val lock = Any()
    private val cache =
        object : LinkedHashMap<String, PreparedTarget>(INITIAL_CAPACITY, LOAD_FACTOR, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, PreparedTarget>?): Boolean = size > MAX_ENTRIES
        }

    fun get(candidate: String): PreparedTarget {
        synchronized(lock) {
            cache[candidate]?.let { return it }
        }
        val prepared = PreparedTarget(candidate)
        synchronized(lock) {
            cache[candidate]?.let { return it }
            cache[candidate] = prepared
        }
        return prepared
    }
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

    fun wordStarts(treatDotAsDelimiter: Boolean): IntArray = if (treatDotAsDelimiter) wordStartsWithDot else wordStartsDefault

    fun wordsLower(treatDotAsDelimiter: Boolean): Array<String> = if (treatDotAsDelimiter) wordsLowerWithDot else wordsLowerDefault

    companion object {
        internal fun from(text: String): PreparedTarget = PreparedTarget(text)
    }
}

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
