package dev.chopchop.search.search

import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.data.UsageStats
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.log2

data class SearchQueryRequest(
    val query: String,
    val apps: List<AppItem> = emptyList(),
    val contacts: List<ContactItem> = emptyList(),
    val files: List<FileItem> = emptyList(),
    val settings: List<SettingItem> = emptyList(),
    val deepFiles: List<FileItem>? = null,
    val enabledCategories: Set<SearchCategory> = SearchCategory.entries.toSet(),
    val appUsage: Map<String, UsageStats> = emptyMap(),
    val settingUsage: Map<String, UsageStats> = emptyMap(),
    val contactUsage: Map<Long, UsageStats> = emptyMap(),
    val recentPackages: List<String> = emptyList(),
    val hiddenApps: Set<String> = emptySet(),
)

data class SearchSnapshot(
    val query: String = "",
    val isZeroState: Boolean = true,
    val zeroStateApps: List<AppItem> = emptyList(),
    val zeroStateSettings: List<SettingItem> = emptyList(),
    val zeroStateContacts: List<ContactItem> = emptyList(),
    val zeroStateFiles: List<FileItem> = emptyList(),
    val recentSwitcherApps: List<AppItem> = emptyList(),
    val appResults: List<AppItem> = emptyList(),
    val contactResults: List<ContactItem> = emptyList(),
    val fileResults: List<FileItem> = emptyList(),
    val settingResults: List<SettingItem> = emptyList(),
    val topAppHit: AppItem? = null,
    val autoJumpCategory: SearchCategory = SearchCategory.APPS,
    val defaultCategory: SearchCategory = SearchCategory.APPS,
    val topAppTier: MatchTier? = null,
    val topSettingTier: MatchTier? = null,
    val topContactTier: MatchTier? = null,
    val topFileTier: MatchTier? = null,
) {
    val topApp: AppItem? = topAppHit ?: appResults.firstOrNull()
    val topSetting: SettingItem? = settingResults.firstOrNull()
    val topContact: ContactItem? = contactResults.firstOrNull()
    val topFile: FileItem? = fileResults.firstOrNull()

    val remainingApps: List<AppItem> =
        when {
            topApp == null || appResults.isEmpty() -> appResults
            appResults[0] == topApp -> appResults.drop(1)
            else -> appResults.filter { it != topApp }
        }
    val remainingSettings: List<SettingItem> =
        if (settingResults.isNotEmpty()) settingResults.drop(1) else emptyList()
    val remainingContacts: List<ContactItem> =
        if (contactResults.isNotEmpty()) contactResults.drop(1) else emptyList()
    val remainingFiles: List<FileItem> =
        if (fileResults.isNotEmpty()) fileResults.drop(1) else emptyList()

    fun matchCountFor(category: SearchCategory): Int =
        when (category) {
            SearchCategory.APPS -> appResults.size
            SearchCategory.SETTINGS -> settingResults.size
            SearchCategory.CONTACTS -> contactResults.size
            SearchCategory.FILES -> fileResults.size
        }

    fun bestTierFor(category: SearchCategory): MatchTier? =
        when (category) {
            SearchCategory.APPS -> topAppTier
            SearchCategory.SETTINGS -> topSettingTier
            SearchCategory.CONTACTS -> topContactTier
            SearchCategory.FILES -> topFileTier
        }
}

class SearchEngine(
    private val clock: () -> Long = System::currentTimeMillis,
) {
    @Volatile
    private var lastCached: CachedRankedSnapshot? = null

    suspend fun search(request: SearchQueryRequest): SearchSnapshot {
        val nowMillis = clock()
        val isAppsEnabled = request.enabledCategories.contains(SearchCategory.APPS)
        val isSettingsEnabled = request.enabledCategories.contains(SearchCategory.SETTINGS)
        val isContactsEnabled = request.enabledCategories.contains(SearchCategory.CONTACTS)
        val isFilesEnabled = request.enabledCategories.contains(SearchCategory.FILES)
        val defaultCategory =
            SearchCategory.entries.firstOrNull { request.enabledCategories.contains(it) }
                ?: SearchCategory.APPS
        val trimmed = request.query.trim()

        if (trimmed.isEmpty()) {
            lastCached = null
            val visibleApps =
                if (request.hiddenApps.isEmpty()) {
                    request.apps
                } else {
                    request.apps.filterNot { it.packageName in request.hiddenApps }
                }
            val zeroStateApps =
                if (isAppsEnabled) {
                    val keys = ArrayList<AppSortKey>(visibleApps.size)
                    for (app in visibleApps) {
                        currentCoroutineContext().ensureActive()
                        val usage = request.appUsage[app.packageName]
                        keys.add(
                            AppSortKey(
                                app = app,
                                launchCount = usage?.launchCount ?: 0,
                                lastLaunchedAtMillis = usage?.lastLaunchedAtMillis ?: 0L,
                                lowercaseLabel = app.lowercaseLabel,
                            ),
                        )
                    }
                    keys.sort()
                    val limit = minOf(MAX_ZERO_STATE_ITEMS, keys.size)
                    val result = ArrayList<AppItem>(limit)
                    for (i in 0 until limit) {
                        result.add(keys[i].app)
                    }
                    result
                } else {
                    emptyList()
                }

            val zeroStateSettings =
                if (isSettingsEnabled) {
                    val keys = ArrayList<SettingSortKey>(request.settings.size)
                    for (i in request.settings.indices) {
                        val setting = request.settings[i]
                        val usage = request.settingUsage[setting.id]
                        keys.add(
                            SettingSortKey(
                                setting = setting,
                                lastLaunchedAtMillis = usage?.lastLaunchedAtMillis ?: 0L,
                                launchCount = usage?.launchCount ?: 0,
                                catalogIndex = i,
                            ),
                        )
                    }
                    keys.sort()
                    val limit = minOf(MAX_ZERO_STATE_ITEMS, keys.size)
                    val result = ArrayList<SettingItem>(limit)
                    for (i in 0 until limit) {
                        result.add(keys[i].setting)
                    }
                    result
                } else {
                    emptyList()
                }

            val zeroStateContacts =
                if (isContactsEnabled) {
                    val uniqueContacts = LinkedHashMap<Long, ContactItem>(request.contacts.size)
                    for (contact in request.contacts) {
                        val existing = uniqueContacts[contact.id]
                        if (existing == null || (!existing.isPrimary && contact.isPrimary)) {
                            uniqueContacts[contact.id] = contact
                        }
                    }
                    val keys = ArrayList<ContactSortKey>(uniqueContacts.size)
                    for (contact in uniqueContacts.values) {
                        val usage = request.contactUsage[contact.id]
                        keys.add(
                            ContactSortKey(
                                contact = contact,
                                isStarred = contact.isStarred,
                                launchCount = usage?.launchCount ?: 0,
                                lastLaunchedAtMillis = usage?.lastLaunchedAtMillis ?: 0L,
                                lowercaseDisplayName = contact.displayName.lowercase(),
                            ),
                        )
                    }
                    keys.sort()
                    val limit = minOf(MAX_ZERO_STATE_ITEMS, keys.size)
                    val result = ArrayList<ContactItem>(limit)
                    for (i in 0 until limit) {
                        result.add(keys[i].contact)
                    }
                    result
                } else {
                    emptyList()
                }

            val zeroStateFiles =
                if (isFilesEnabled) {
                    request.files.take(MAX_ZERO_STATE_ITEMS)
                } else {
                    emptyList()
                }

            val recentSwitcherApps =
                if (!isAppsEnabled) {
                    emptyList()
                } else {
                    val frequentPackages = zeroStateApps.map { it.packageName }.toSet()
                    if (request.recentPackages.isNotEmpty()) {
                        val appByPackage = HashMap<String, AppItem>(visibleApps.size)
                        for (app in visibleApps) {
                            appByPackage.putIfAbsent(app.packageName, app)
                        }
                        request.recentPackages
                            .mapNotNull { appByPackage[it] }
                            .distinctBy { it.packageName }
                            .filter { !frequentPackages.contains(it.packageName) }
                            .take(MAX_RECENT_SWITCHER_APPS)
                    } else {
                        val usedApps = ArrayList<AppRecentSortKey>()
                        val seenPackages = HashSet<String>()
                        for (app in visibleApps) {
                            currentCoroutineContext().ensureActive()
                            if (!seenPackages.add(app.packageName)) continue
                            if (frequentPackages.contains(app.packageName)) continue
                            val usage = request.appUsage[app.packageName]
                            val lastLaunched = usage?.lastLaunchedAtMillis ?: 0L
                            if (lastLaunched > 0L) {
                                usedApps.add(
                                    AppRecentSortKey(
                                        app = app,
                                        lastLaunchedAtMillis = lastLaunched,
                                        launchCount = usage?.launchCount ?: 0,
                                        lowercaseLabel = app.lowercaseLabel,
                                    ),
                                )
                            }
                        }
                        usedApps.sort()
                        val limit = minOf(MAX_RECENT_SWITCHER_APPS, usedApps.size)
                        val fallback = ArrayList<AppItem>(limit)
                        for (i in 0 until limit) {
                            fallback.add(usedApps[i].app)
                        }
                        fallback
                    }
                }

            return SearchSnapshot(
                query = request.query,
                isZeroState = true,
                zeroStateApps = zeroStateApps,
                zeroStateSettings = zeroStateSettings,
                zeroStateContacts = zeroStateContacts,
                zeroStateFiles = zeroStateFiles,
                recentSwitcherApps = recentSwitcherApps,
                autoJumpCategory = defaultCategory,
                defaultCategory = defaultCategory,
            )
        }

        val effectiveDeepFiles = if (isFilesEnabled) request.deepFiles else null
        val cached = lastCached
        if (
            cached != null &&
            cached.trimmedQuery == trimmed &&
            cached.apps === request.apps &&
            cached.hiddenApps == request.hiddenApps &&
            cached.contacts === request.contacts &&
            cached.files === request.files &&
            cached.settings === request.settings &&
            cached.deepFiles === effectiveDeepFiles &&
            cached.enabledCategories == request.enabledCategories &&
            cached.appUsage == request.appUsage &&
            cached.settingUsage == request.settingUsage &&
            cached.contactUsage == request.contactUsage
        ) {
            return if (cached.snapshot.query == request.query) {
                cached.snapshot
            } else {
                cached.snapshot.copy(query = request.query)
            }
        }

        val visibleApps =
            if (!isAppsEnabled || request.hiddenApps.isEmpty()) {
                request.apps
            } else {
                request.apps.filterNot { it.packageName in request.hiddenApps }
            }
        val pq = FuzzyMatcher.PreparedQuery(trimmed)
        val (rankedApps, rankedContacts, rankedFiles, rankedSettings) =
            coroutineScope {
                val appsDeferred =
                    async {
                        if (isAppsEnabled) {
                            rankApps(visibleApps, pq, request.appUsage, nowMillis)
                        } else {
                            emptyList()
                        }
                    }
                val contactsDeferred =
                    async {
                        if (isContactsEnabled) {
                            rankContacts(request.contacts, pq, request.contactUsage, nowMillis)
                        } else {
                            emptyList()
                        }
                    }
                val filesDeferred =
                    async {
                        if (isFilesEnabled) {
                            currentCoroutineContext().ensureActive()
                            val combinedFiles =
                                if (effectiveDeepFiles != null) {
                                    (request.files + effectiveDeepFiles).distinctBy { it.path }
                                } else {
                                    request.files
                                }
                            rankFiles(combinedFiles, pq)
                        } else {
                            emptyList()
                        }
                    }
                val settingsDeferred =
                    async {
                        if (isSettingsEnabled) {
                            rankSettings(request.settings, pq, request.settingUsage, nowMillis)
                        } else {
                            emptyList()
                        }
                    }

                RankedResults(
                    apps = appsDeferred.await(),
                    contacts = contactsDeferred.await(),
                    files = filesDeferred.await(),
                    settings = settingsDeferred.await(),
                )
            }

        val appResults = rankedApps.map { it.item }
        val topAppHit = if (isAppsEnabled) findTopAppHit(rankedApps) else null
        val contactResults = rankedContacts.map { it.item }
        val fileResults = rankedFiles.map { it.item }
        val settingResults = rankedSettings.map { it.item }

        val autoJumpCategory =
            if (appResults.isNotEmpty() &&
                (rankedApps.firstOrNull()?.tier?.baseScore ?: 0) >= MatchTier.SUBSEQUENCE.baseScore
            ) {
                SearchCategory.APPS
            } else {
                val candidates =
                    listOfNotNull(
                        if (appResults.isNotEmpty()) {
                            SearchCategory.APPS to (rankedApps.firstOrNull()?.score ?: 0)
                        } else {
                            null
                        },
                        if (settingResults.isNotEmpty()) {
                            SearchCategory.SETTINGS to (rankedSettings.firstOrNull()?.score ?: 0)
                        } else {
                            null
                        },
                        if (contactResults.isNotEmpty()) {
                            SearchCategory.CONTACTS to (rankedContacts.firstOrNull()?.score ?: 0)
                        } else {
                            null
                        },
                        if (fileResults.isNotEmpty()) {
                            SearchCategory.FILES to (rankedFiles.firstOrNull()?.score ?: 0)
                        } else {
                            null
                        },
                    )
                val best = candidates.filter { it.second > 0 }.maxByOrNull { it.second }
                best?.first ?: defaultCategory
            }

        val snapshot =
            SearchSnapshot(
                query = request.query,
                isZeroState = false,
                appResults = appResults,
                contactResults = contactResults,
                fileResults = fileResults,
                settingResults = settingResults,
                topAppHit = topAppHit,
                autoJumpCategory = autoJumpCategory,
                defaultCategory = defaultCategory,
                topAppTier = rankedApps.firstOrNull()?.tier,
                topSettingTier = rankedSettings.firstOrNull()?.tier,
                topContactTier = rankedContacts.firstOrNull()?.tier,
                topFileTier = rankedFiles.firstOrNull()?.tier,
            )

        lastCached =
            CachedRankedSnapshot(
                trimmedQuery = trimmed,
                apps = request.apps,
                hiddenApps = request.hiddenApps,
                contacts = request.contacts,
                files = request.files,
                settings = request.settings,
                deepFiles = effectiveDeepFiles,
                enabledCategories = request.enabledCategories,
                appUsage = request.appUsage,
                settingUsage = request.settingUsage,
                contactUsage = request.contactUsage,
                snapshot = snapshot,
            )

        return snapshot
    }

    private suspend fun rankApps(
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
            usageSelector = { appUsage[it.packageName] ?: UsageStats() },
            nowMillis = nowMillis,
        )
    }

    private fun findTopAppHit(ranked: List<FuzzyMatchResult<AppItem>>): AppItem? {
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

    private suspend fun rankContacts(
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
                (queryDigits.length >= 3 && queryDigits.length.toFloat() / q.length >= 0.5f)

        for (contact in contacts) {
            currentCoroutineContext().ensureActive()
            val usage = contactUsage[contact.id] ?: UsageStats()
            val nameResult =
                FuzzyMatcher.matchPrepared(
                    candidate = contact.displayName,
                    pq = pq,
                    usage = usage,
                    nowMillis = nowMillis,
                )
            val nickResult =
                if (!contact.nickname.isNullOrBlank()) {
                    FuzzyMatcher.matchPrepared(
                        candidate = contact.nickname,
                        pq = pq,
                        usage = usage,
                        nowMillis = nowMillis,
                    )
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
                    val phoneDigits = contact.digitsOnlyPhone
                    val usageBoost = computeUsageBoost(usage, nowMillis)
                    when {
                        phoneDigits.startsWith(queryDigits) ->
                            FuzzyMatchResult(
                                item = contact,
                                tier = MatchTier.EXACT_OR_PREFIX,
                                score = MatchTier.EXACT_OR_PREFIX.baseScore + PHONE_MATCH_BONUS + usageBoost,
                            )
                        queryDigits.length >= 3 && phoneDigits.contains(queryDigits) ->
                            FuzzyMatchResult(
                                item = contact,
                                tier = MatchTier.SUBSEQUENCE,
                                score = MatchTier.SUBSEQUENCE.baseScore + PHONE_MATCH_BONUS + usageBoost,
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
            )
    }

    private suspend fun rankSettings(
        settings: List<SettingItem>,
        pq: FuzzyMatcher.PreparedQuery,
        settingUsage: Map<String, UsageStats>,
        nowMillis: Long,
    ): List<FuzzyMatchResult<SettingItem>> {
        if (pq.trimmed.isEmpty() || settings.isEmpty()) return emptyList()

        val results = mutableListOf<FuzzyMatchResult<SettingItem>>()

        for (setting in settings) {
            currentCoroutineContext().ensureActive()
            val usage = settingUsage[setting.id] ?: UsageStats()
            val titleMatch =
                FuzzyMatcher.matchPrepared(
                    candidate = setting.title,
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
                for (keyword in setting.keywords) {
                    val km =
                        FuzzyMatcher.matchPrepared(
                            candidate = keyword,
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

                if (bestScore < FuzzyMatcher.MAX_BASE_MATCH_SCORE && setting.summary != null) {
                    val summaryMatch =
                        FuzzyMatcher.matchPrepared(
                            candidate = setting.summary,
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
                results.add(
                    FuzzyMatchResult(
                        item = setting,
                        tier = bestTier,
                        score = bestScore,
                    ),
                )
            }
        }

        return results
            .sortedWith(
                compareByDescending<FuzzyMatchResult<SettingItem>> { it.score }
                    .thenBy { it.item.title },
            )
    }

    companion object {
        const val MAX_ZERO_STATE_ITEMS = 4
        const val MAX_RECENT_SWITCHER_APPS = 4
        const val MAX_DEEP_SEARCH_FILES = 25
        private const val TOP_APP_HIT_MIN_GAP = 2_000
        private const val TITLE_MATCH_BONUS = 200
        private const val PHONE_MATCH_BONUS = 100

        internal fun filterFiles(
            files: List<FileItem>,
            query: String,
            maxResults: Int = MAX_DEEP_SEARCH_FILES,
        ): List<FileItem> {
            val pq = FuzzyMatcher.PreparedQuery(query)
            return rankFiles(files, pq, maxResults).map { it.item }
        }

        private fun rankFiles(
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
                )

            if (fastMatches.size >= 3 || pq.trimmed.length < 4) {
                return if (maxResults < fastMatches.size) fastMatches.take(maxResults) else fastMatches
            }

            return FuzzyMatcher.rankPrepared(
                items = files,
                pq = pq,
                labelSelector = { it.displayName },
                fastPassOnly = false,
                treatDotAsDelimiter = true,
                maxResults = maxResults,
            )
        }
    }
}

private fun computeUsageBoost(
    usage: UsageStats,
    nowMillis: Long,
): Int {
    val frequencyBoost =
        minOf(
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
    return frequencyBoost + recencyBonus
}

private class AppSortKey(
    val app: AppItem,
    val launchCount: Int,
    val lastLaunchedAtMillis: Long,
    val lowercaseLabel: String,
) : Comparable<AppSortKey> {
    override fun compareTo(other: AppSortKey): Int {
        val countCmp = other.launchCount.compareTo(this.launchCount)
        if (countCmp != 0) return countCmp
        val timeCmp = other.lastLaunchedAtMillis.compareTo(this.lastLaunchedAtMillis)
        if (timeCmp != 0) return timeCmp
        return this.lowercaseLabel.compareTo(other.lowercaseLabel)
    }
}

private class AppRecentSortKey(
    val app: AppItem,
    val lastLaunchedAtMillis: Long,
    val launchCount: Int,
    val lowercaseLabel: String,
) : Comparable<AppRecentSortKey> {
    override fun compareTo(other: AppRecentSortKey): Int {
        val timeCmp = other.lastLaunchedAtMillis.compareTo(this.lastLaunchedAtMillis)
        if (timeCmp != 0) return timeCmp
        val countCmp = other.launchCount.compareTo(this.launchCount)
        if (countCmp != 0) return countCmp
        return this.lowercaseLabel.compareTo(other.lowercaseLabel)
    }
}

private class SettingSortKey(
    val setting: SettingItem,
    val lastLaunchedAtMillis: Long,
    val launchCount: Int,
    val catalogIndex: Int,
) : Comparable<SettingSortKey> {
    override fun compareTo(other: SettingSortKey): Int {
        val thisUsed = this.lastLaunchedAtMillis > 0L
        val otherUsed = other.lastLaunchedAtMillis > 0L
        if (thisUsed && !otherUsed) return -1
        if (!thisUsed && otherUsed) return 1
        if (thisUsed) {
            val timeCmp = other.lastLaunchedAtMillis.compareTo(this.lastLaunchedAtMillis)
            if (timeCmp != 0) return timeCmp
            val countCmp = other.launchCount.compareTo(this.launchCount)
            if (countCmp != 0) return countCmp
            return this.catalogIndex.compareTo(other.catalogIndex)
        }
        return this.catalogIndex.compareTo(other.catalogIndex)
    }
}

private class ContactSortKey(
    val contact: ContactItem,
    val isStarred: Boolean,
    val launchCount: Int,
    val lastLaunchedAtMillis: Long,
    val lowercaseDisplayName: String,
) : Comparable<ContactSortKey> {
    override fun compareTo(other: ContactSortKey): Int {
        val starredCmp = other.isStarred.compareTo(this.isStarred)
        if (starredCmp != 0) return starredCmp
        val countCmp = other.launchCount.compareTo(this.launchCount)
        if (countCmp != 0) return countCmp
        val timeCmp = other.lastLaunchedAtMillis.compareTo(this.lastLaunchedAtMillis)
        if (timeCmp != 0) return timeCmp
        return this.lowercaseDisplayName.compareTo(other.lowercaseDisplayName)
    }
}

private data class CachedRankedSnapshot(
    val trimmedQuery: String,
    val apps: List<AppItem>,
    val hiddenApps: Set<String>,
    val contacts: List<ContactItem>,
    val files: List<FileItem>,
    val settings: List<SettingItem>,
    val deepFiles: List<FileItem>?,
    val enabledCategories: Set<SearchCategory>,
    val appUsage: Map<String, UsageStats>,
    val settingUsage: Map<String, UsageStats>,
    val contactUsage: Map<Long, UsageStats>,
    val snapshot: SearchSnapshot,
)

private data class RankedResults(
    val apps: List<FuzzyMatchResult<AppItem>>,
    val contacts: List<FuzzyMatchResult<ContactItem>>,
    val files: List<FuzzyMatchResult<FileItem>>,
    val settings: List<FuzzyMatchResult<SettingItem>>,
)
