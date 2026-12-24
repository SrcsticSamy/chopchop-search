package dev.chopchop.search.search

import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.data.UsageStats
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal data class RankedResults(
    val apps: List<FuzzyMatchResult<AppItem>>,
    val contacts: List<FuzzyMatchResult<ContactItem>>,
    val files: List<FuzzyMatchResult<FileItem>>,
    val settings: List<FuzzyMatchResult<SettingItem>>,
)

internal object SearchRanker {
    private const val TOP_APP_HIT_MIN_GAP = 2_000
    private const val TITLE_MATCH_BONUS = 200
    private const val PHONE_MATCH_BONUS = 100
    private const val FAST_FILE_MATCH_THRESHOLD = 3
    private const val MIN_FUZZY_FILE_QUERY_LENGTH = 4
    private const val MIN_PHONE_QUERY_DIGITS = 3
    private const val MIN_PHONE_DIGIT_RATIO = 0.5f

    suspend fun rankApps(
        apps: List<AppItem>,
        pq: FuzzyMatcher.PreparedQuery,
        appUsage: Map<String, UsageStats>,
        nowMillis: Long,
    ): List<FuzzyMatchResult<AppItem>> {
        if (pq.trimmed.isEmpty()) return emptyList()
        currentCoroutineContext().ensureActive()
        return FuzzyMatcher.rankPrepared(
            items = apps,
            pq = pq,
            labelSelector = { it.label },
            usageSelector = { appUsage[it.packageName] ?: EMPTY_USAGE_STATS },
            nowMillis = nowMillis,
            targetSelector = { it.preparedLabel },
        )
    }

    fun findTopAppHit(ranked: List<FuzzyMatchResult<AppItem>>): AppItem? {
        if (ranked.isEmpty()) return null
        val top = ranked[0]
        if (top.tier == MatchTier.EXACT_OR_PREFIX || top.tier == MatchTier.ACRONYM) {
            return top.item
        }
        val secondScore = ranked.getOrNull(1)?.score ?: 0
        if (top.score - secondScore >= TOP_APP_HIT_MIN_GAP) {
            return top.item
        }
        return null
    }

    fun resolveAutoJumpCategory(
        ranked: RankedResults,
        defaultCategory: SearchCategory,
    ): SearchCategory {
        if (ranked.apps.isNotEmpty() &&
            (
                ranked.apps
                    .firstOrNull()
                    ?.tier
                    ?.baseScore ?: 0
            ) >= MatchTier.SUBSEQUENCE.baseScore
        ) {
            return SearchCategory.APPS
        }

        val candidates =
            listOfNotNull(
                ranked.apps.firstOrNull()?.let { SearchCategory.APPS to it.score },
                ranked.settings.firstOrNull()?.let { SearchCategory.SETTINGS to it.score },
                ranked.contacts.firstOrNull()?.let { SearchCategory.CONTACTS to it.score },
                ranked.files.firstOrNull()?.let { SearchCategory.FILES to it.score },
            )
        return candidates
            .filter { it.second > 0 }
            .maxByOrNull { it.second }
            ?.first ?: defaultCategory
    }

    suspend fun rankContacts(
        contacts: List<ContactItem>,
        pq: FuzzyMatcher.PreparedQuery,
        contactUsage: Map<Long, UsageStats>,
        nowMillis: Long,
    ): List<FuzzyMatchResult<ContactItem>> {
        val q = pq.trimmed
        if (q.isEmpty()) return emptyList()

        val results = mutableListOf<FuzzyMatchResult<ContactItem>>()
        val queryDigits = q.filter { it.isDigit() }
        val isPhoneNumberQuery =
            (q.all { it.isDigit() || it in "+- ()" } && queryDigits.isNotEmpty()) ||
                (queryDigits.length >= MIN_PHONE_QUERY_DIGITS && queryDigits.length.toFloat() / q.length >= MIN_PHONE_DIGIT_RATIO)

        for (contact in contacts) {
            currentCoroutineContext().ensureActive()
            val usage = contactUsage[contact.id] ?: EMPTY_USAGE_STATS
            val nameResult =
                FuzzyMatcher.matchPreparedTarget(
                    target = contact.preparedDisplayName,
                    pq = pq,
                    usage = usage,
                    nowMillis = nowMillis,
                )
            val nickTarget = contact.preparedNickname
            val nickResult =
                if (!contact.nickname.isNullOrBlank() && nickTarget != null) {
                    FuzzyMatcher.matchPreparedTarget(
                        target = nickTarget,
                        pq = pq,
                        usage = usage,
                        nowMillis = nowMillis,
                    )
                } else {
                    null
                }

            val bestFuzzy =
                when {
                    nameResult != null && nickResult != null -> if (nickResult.score > nameResult.score) nickResult else nameResult
                    nameResult != null -> nameResult
                    nickResult != null -> nickResult
                    else -> null
                }

            val matchedResult =
                if (bestFuzzy != null) {
                    FuzzyMatchResult(item = contact, tier = bestFuzzy.tier, score = bestFuzzy.score)
                } else if (isPhoneNumberQuery) {
                    matchContactPhone(contact, queryDigits, usage, nowMillis)
                } else {
                    null
                }

            if (matchedResult != null) {
                results.add(matchedResult)
            }
        }

        return results.sortedWith(
            compareByDescending<FuzzyMatchResult<ContactItem>> { it.score }
                .thenBy { it.item.displayName },
        )
    }

    private fun matchContactPhone(
        contact: ContactItem,
        queryDigits: String,
        usage: UsageStats,
        nowMillis: Long,
    ): FuzzyMatchResult<ContactItem>? {
        val phoneDigits = contact.digitsOnlyPhone
        val usageBoost = computeUsageBoost(usage, nowMillis)
        return when {
            phoneDigits.startsWith(queryDigits) ->
                FuzzyMatchResult(
                    item = contact,
                    tier = MatchTier.EXACT_OR_PREFIX,
                    score = MatchTier.EXACT_OR_PREFIX.baseScore + PHONE_MATCH_BONUS + usageBoost,
                )
            queryDigits.length >= MIN_PHONE_QUERY_DIGITS && phoneDigits.contains(queryDigits) ->
                FuzzyMatchResult(
                    item = contact,
                    tier = MatchTier.SUBSEQUENCE,
                    score = MatchTier.SUBSEQUENCE.baseScore + PHONE_MATCH_BONUS + usageBoost,
                )
            else -> null
        }
    }

    suspend fun rankSettings(
        settings: List<SettingItem>,
        pq: FuzzyMatcher.PreparedQuery,
        settingUsage: Map<String, UsageStats>,
        nowMillis: Long,
    ): List<FuzzyMatchResult<SettingItem>> {
        if (pq.trimmed.isEmpty() || settings.isEmpty()) return emptyList()

        val results = mutableListOf<FuzzyMatchResult<SettingItem>>()

        for (setting in settings) {
            currentCoroutineContext().ensureActive()
            val usage = settingUsage[setting.id] ?: EMPTY_USAGE_STATS
            val titleMatch =
                FuzzyMatcher.matchPreparedTarget(
                    target = setting.preparedTitle,
                    pq = pq,
                    usage = usage,
                    nowMillis = nowMillis,
                )
            var bestScore = -1
            var bestTier: MatchTier? = null

            if (titleMatch != null) {
                bestScore = titleMatch.score + TITLE_MATCH_BONUS
                bestTier = titleMatch.tier
            }

            if (bestScore < FuzzyMatcher.MAX_BASE_MATCH_SCORE) {
                var bestKeywordScore = -1
                var bestKeywordTier: MatchTier? = null
                for (keywordTarget in setting.preparedKeywords) {
                    val km =
                        FuzzyMatcher.matchPreparedTarget(
                            target = keywordTarget,
                            pq = pq,
                            usage = usage,
                            nowMillis = nowMillis,
                            fastPassOnly = true,
                        )
                    if (km != null && km.score > bestKeywordScore) {
                        bestKeywordScore = km.score
                        bestKeywordTier = km.tier
                    }
                }

                if (bestKeywordTier != null && bestKeywordScore > bestScore) {
                    bestScore = bestKeywordScore
                    bestTier = bestKeywordTier
                }

                val summaryTarget = setting.preparedSummary
                if (bestScore < FuzzyMatcher.MAX_BASE_MATCH_SCORE && summaryTarget != null) {
                    val summaryMatch =
                        FuzzyMatcher.matchPreparedTarget(
                            target = summaryTarget,
                            pq = pq,
                            usage = usage,
                            nowMillis = nowMillis,
                            fastPassOnly = true,
                        )
                    if (summaryMatch != null && summaryMatch.score > bestScore) {
                        bestScore = summaryMatch.score
                        bestTier = summaryMatch.tier
                    }
                }
            }

            if (bestTier != null && bestScore > 0) {
                results.add(FuzzyMatchResult(item = setting, tier = bestTier, score = bestScore))
            }
        }

        return results.sortedWith(
            compareByDescending<FuzzyMatchResult<SettingItem>> { it.score }
                .thenBy { it.item.title },
        )
    }

    fun rankFiles(
        files: List<FileItem>,
        pq: FuzzyMatcher.PreparedQuery,
        maxResults: Int = Int.MAX_VALUE,
    ): List<FuzzyMatchResult<FileItem>> {
        if (pq.trimmed.isEmpty() || files.isEmpty()) return emptyList()

        val fastMatches =
            FuzzyMatcher.rankPrepared(
                items = files,
                pq = pq,
                labelSelector = { it.displayName },
                fastPassOnly = true,
                treatDotAsDelimiter = true,
                targetSelector = { it.preparedDisplayName },
            )

        if (fastMatches.size >= FAST_FILE_MATCH_THRESHOLD || pq.trimmed.length < MIN_FUZZY_FILE_QUERY_LENGTH) {
            return if (maxResults < fastMatches.size) fastMatches.take(maxResults) else fastMatches
        }

        return FuzzyMatcher.rankPrepared(
            items = files,
            pq = pq,
            labelSelector = { it.displayName },
            fastPassOnly = false,
            treatDotAsDelimiter = true,
            maxResults = maxResults,
            targetSelector = { it.preparedDisplayName },
        )
    }
}
