package dev.chopchop.search.search

import dev.chopchop.search.data.SearchCategory
import dev.chopchop.search.data.UsageStats
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal object ZeroStateBuilder {
    suspend fun build(
        request: SearchQueryRequest,
        defaultCategory: SearchCategory,
    ): SearchSnapshot {
        val isAppsEnabled = request.enabledCategories.contains(SearchCategory.APPS)
        val isSettingsEnabled = request.enabledCategories.contains(SearchCategory.SETTINGS)
        val isContactsEnabled = request.enabledCategories.contains(SearchCategory.CONTACTS)
        val isFilesEnabled = request.enabledCategories.contains(SearchCategory.FILES)

        val visibleApps =
            if (request.hiddenApps.isEmpty()) {
                request.apps
            } else {
                request.apps.filterNot { it.packageName in request.hiddenApps }
            }

        val zeroStateApps =
            if (isAppsEnabled) {
                buildZeroStateApps(visibleApps, request.appUsage)
            } else {
                emptyList()
            }

        val zeroStateSettings =
            if (isSettingsEnabled) {
                buildZeroStateSettings(request.settings, request.settingUsage)
            } else {
                emptyList()
            }

        val zeroStateContacts =
            if (isContactsEnabled) {
                buildZeroStateContacts(request.contacts, request.contactUsage)
            } else {
                emptyList()
            }

        val zeroStateFiles =
            if (isFilesEnabled) {
                request.files.take(SearchEngine.MAX_ZERO_STATE_ITEMS)
            } else {
                emptyList()
            }

        val recentSwitcherApps =
            if (!isAppsEnabled) {
                emptyList()
            } else {
                buildRecentSwitcherApps(
                    visibleApps = visibleApps,
                    zeroStateApps = zeroStateApps,
                    recentPackages = request.recentPackages,
                    appUsage = request.appUsage,
                )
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

    private suspend fun buildZeroStateApps(
        visibleApps: List<AppItem>,
        appUsage: Map<String, UsageStats>,
    ): List<AppItem> {
        val keys = ArrayList<AppSortKey>(visibleApps.size)
        for (app in visibleApps) {
            currentCoroutineContext().ensureActive()
            val usage = appUsage[app.packageName]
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
        val limit = minOf(SearchEngine.MAX_ZERO_STATE_ITEMS, keys.size)
        return ArrayList<AppItem>(limit).apply {
            for (i in 0 until limit) add(keys[i].app)
        }
    }

    private fun buildZeroStateSettings(
        settings: List<SettingItem>,
        settingUsage: Map<String, UsageStats>,
    ): List<SettingItem> {
        val keys = ArrayList<SettingSortKey>(settings.size)
        for (i in settings.indices) {
            val setting = settings[i]
            val usage = settingUsage[setting.id]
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
        val limit = minOf(SearchEngine.MAX_ZERO_STATE_ITEMS, keys.size)
        return ArrayList<SettingItem>(limit).apply {
            for (i in 0 until limit) add(keys[i].setting)
        }
    }

    private fun buildZeroStateContacts(
        contacts: List<ContactItem>,
        contactUsage: Map<Long, UsageStats>,
    ): List<ContactItem> {
        val uniqueContacts = LinkedHashMap<Long, ContactItem>(contacts.size)
        for (contact in contacts) {
            val existing = uniqueContacts[contact.id]
            if (existing == null || (!existing.isPrimary && contact.isPrimary)) {
                uniqueContacts[contact.id] = contact
            }
        }
        val keys = ArrayList<ContactSortKey>(uniqueContacts.size)
        for (contact in uniqueContacts.values) {
            val usage = contactUsage[contact.id]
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
        val limit = minOf(SearchEngine.MAX_ZERO_STATE_ITEMS, keys.size)
        return ArrayList<ContactItem>(limit).apply {
            for (i in 0 until limit) add(keys[i].contact)
        }
    }

    private suspend fun buildRecentSwitcherApps(
        visibleApps: List<AppItem>,
        zeroStateApps: List<AppItem>,
        recentPackages: List<String>,
        appUsage: Map<String, UsageStats>,
    ): List<AppItem> {
        val frequentPackages = zeroStateApps.map { it.packageName }.toSet()
        if (recentPackages.isNotEmpty()) {
            val appByPackage = HashMap<String, AppItem>(visibleApps.size)
            for (app in visibleApps) {
                appByPackage.putIfAbsent(app.packageName, app)
            }
            return recentPackages
                .mapNotNull { appByPackage[it] }
                .distinctBy { it.packageName }
                .filter { !frequentPackages.contains(it.packageName) }
                .take(SearchEngine.MAX_RECENT_SWITCHER_APPS)
        }

        val usedApps = ArrayList<AppRecentSortKey>()
        val seenPackages = HashSet<String>()
        for (app in visibleApps) {
            currentCoroutineContext().ensureActive()
            if (!seenPackages.add(app.packageName)) continue
            if (frequentPackages.contains(app.packageName)) continue
            val usage = appUsage[app.packageName]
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
        val limit = minOf(SearchEngine.MAX_RECENT_SWITCHER_APPS, usedApps.size)
        return ArrayList<AppItem>(limit).apply {
            for (i in 0 until limit) add(usedApps[i].app)
        }
    }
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
