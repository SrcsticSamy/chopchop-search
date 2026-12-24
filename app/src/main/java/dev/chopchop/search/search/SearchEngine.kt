package dev.chopchop.search.search

import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.data.UsageStats
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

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

    @Volatile
    private var lastZeroStateCached: CachedZeroStateSnapshot? = null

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
            val cachedZero = lastZeroStateCached
            if (cachedZero != null && cachedZero.matches(request)) {
                return if (cachedZero.snapshot.query == request.query) {
                    cachedZero.snapshot
                } else {
                    cachedZero.snapshot.copy(query = request.query)
                }
            }
            val zeroSnapshot = ZeroStateBuilder.build(request, defaultCategory)
            lastZeroStateCached =
                CachedZeroStateSnapshot(
                    apps = request.apps,
                    contacts = request.contacts,
                    files = request.files,
                    settings = request.settings,
                    hiddenApps = request.hiddenApps,
                    enabledCategories = request.enabledCategories,
                    appUsage = request.appUsage,
                    settingUsage = request.settingUsage,
                    contactUsage = request.contactUsage,
                    recentPackages = request.recentPackages,
                    snapshot = zeroSnapshot,
                )
            return zeroSnapshot
        }

        val effectiveDeepFiles = if (isFilesEnabled) request.deepFiles else null
        val cached = lastCached
        if (cached != null && cached.matches(request, trimmed, effectiveDeepFiles)) {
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
        val ranked =
            coroutineScope {
                val appsDeferred =
                    async {
                        if (isAppsEnabled) {
                            SearchRanker.rankApps(visibleApps, pq, request.appUsage, nowMillis)
                        } else {
                            emptyList()
                        }
                    }
                val contactsDeferred =
                    async {
                        if (isContactsEnabled) {
                            SearchRanker.rankContacts(request.contacts, pq, request.contactUsage, nowMillis)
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
                            SearchRanker.rankFiles(combinedFiles, pq)
                        } else {
                            emptyList()
                        }
                    }
                val settingsDeferred =
                    async {
                        if (isSettingsEnabled) {
                            SearchRanker.rankSettings(request.settings, pq, request.settingUsage, nowMillis)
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

        val snapshot =
            SearchSnapshot(
                query = request.query,
                isZeroState = false,
                appResults = ranked.apps.map { it.item },
                contactResults = ranked.contacts.map { it.item },
                fileResults = ranked.files.map { it.item },
                settingResults = ranked.settings.map { it.item },
                topAppHit = if (isAppsEnabled) SearchRanker.findTopAppHit(ranked.apps) else null,
                autoJumpCategory = SearchRanker.resolveAutoJumpCategory(ranked, defaultCategory),
                defaultCategory = defaultCategory,
                topAppTier = ranked.apps.firstOrNull()?.tier,
                topSettingTier = ranked.settings.firstOrNull()?.tier,
                topContactTier = ranked.contacts.firstOrNull()?.tier,
                topFileTier = ranked.files.firstOrNull()?.tier,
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

    companion object {
        const val MAX_ZERO_STATE_ITEMS = 4
        const val MAX_RECENT_SWITCHER_APPS = 4
        const val MAX_DEEP_SEARCH_FILES = 25

        internal fun filterFiles(
            files: List<FileItem>,
            query: String,
            maxResults: Int = MAX_DEEP_SEARCH_FILES,
        ): List<FileItem> = SearchRanker.rankFiles(files, FuzzyMatcher.PreparedQuery(query), maxResults).map { it.item }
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
) {
    fun matches(
        request: SearchQueryRequest,
        trimmed: String,
        effectiveDeepFiles: List<FileItem>?,
    ): Boolean =
        trimmedQuery == trimmed &&
            apps === request.apps &&
            hiddenApps == request.hiddenApps &&
            contacts === request.contacts &&
            files === request.files &&
            settings === request.settings &&
            deepFiles === effectiveDeepFiles &&
            enabledCategories == request.enabledCategories &&
            appUsage == request.appUsage &&
            settingUsage == request.settingUsage &&
            contactUsage == request.contactUsage
}

private data class CachedZeroStateSnapshot(
    val apps: List<AppItem>,
    val contacts: List<ContactItem>,
    val files: List<FileItem>,
    val settings: List<SettingItem>,
    val hiddenApps: Set<String>,
    val enabledCategories: Set<SearchCategory>,
    val appUsage: Map<String, UsageStats>,
    val settingUsage: Map<String, UsageStats>,
    val contactUsage: Map<Long, UsageStats>,
    val recentPackages: List<String>,
    val snapshot: SearchSnapshot,
) {
    fun matches(request: SearchQueryRequest): Boolean =
        apps === request.apps &&
            contacts === request.contacts &&
            files === request.files &&
            settings === request.settings &&
            recentPackages === request.recentPackages &&
            hiddenApps == request.hiddenApps &&
            enabledCategories == request.enabledCategories &&
            appUsage == request.appUsage &&
            settingUsage == request.settingUsage &&
            contactUsage == request.contactUsage
}
