package dev.chopchop.search.search

/**
 * Pure Kotlin search filter ranking [ContactItem] entries by query.
 *
 * Evaluates display name and nickname using [FuzzyMatcher], with phone number
 * substring fallback for numeric queries.
 */
object ContactSearchFilter {
    fun rank(
        contacts: List<ContactItem>,
        query: String,
        maxResults: Int = SearchConstants.MAX_SEARCH_CONTACTS,
    ): List<FuzzyMatchResult<ContactItem>> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()

        val results = mutableListOf<FuzzyMatchResult<ContactItem>>()
        val queryDigits = q.filter { it.isDigit() }
        val isPhoneNumberQuery =
            (q.all { it.isDigit() || it in "+- ()" } && queryDigits.isNotEmpty()) ||
                (queryDigits.length >= 3 && queryDigits.length.toFloat() / q.length >= 0.5f)

        for (contact in contacts) {
            val nameResult = FuzzyMatcher.match(contact.displayName, q)
            val nickResult =
                if (!contact.nickname.isNullOrBlank()) {
                    FuzzyMatcher.match(contact.nickname, q)
                } else {
                    null
                }

            val bestFuzzy =
                when {
                    nameResult != null && nickResult != null -> {
                        if (nickResult.score > nameResult.score) nickResult else nameResult
                    }
                    nameResult != null -> nameResult
                    nickResult != null -> nickResult
                    else -> null
                }

            val matchedResult =
                if (bestFuzzy != null) {
                    FuzzyMatchResult(
                        item = contact,
                        tier = bestFuzzy.tier,
                        score = bestFuzzy.score,
                    )
                } else if (isPhoneNumberQuery) {
                    val phoneDigits = contact.phoneNumber.filter { it.isDigit() }
                    when {
                        phoneDigits.startsWith(queryDigits) ->
                            FuzzyMatchResult(
                                item = contact,
                                tier = MatchTier.EXACT_OR_PREFIX,
                                score = MatchTier.EXACT_OR_PREFIX.baseScore + 100,
                            )
                        queryDigits.length >= 3 && phoneDigits.contains(queryDigits) ->
                            FuzzyMatchResult(
                                item = contact,
                                tier = MatchTier.SUBSEQUENCE,
                                score = MatchTier.SUBSEQUENCE.baseScore + 100,
                            )
                        else -> null
                    }
                } else {
                    null
                }

            if (matchedResult != null) {
                results.add(matchedResult)
            }
        }

        return results
            .sortedWith(
                compareByDescending<FuzzyMatchResult<ContactItem>> { it.score }
                    .thenBy { it.item.displayName },
            ).take(maxResults)
    }

    fun filter(
        contacts: List<ContactItem>,
        query: String,
        maxResults: Int = SearchConstants.MAX_SEARCH_CONTACTS,
    ): List<ContactItem> = rank(contacts, query, maxResults).map { it.item }
}
