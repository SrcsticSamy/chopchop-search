package dev.chopchop.search.data

internal object UsageStatsSerializer {
    const val MAX_ENTRIES = 100

    fun parse(rawSet: Set<String>?): Map<String, UsageStats> {
        if (rawSet.isNullOrEmpty()) return emptyMap()
        val map = LinkedHashMap<String, UsageStats>(rawSet.size)
        forEachParsedEntry(rawSet) { key, count, timestamp ->
            map[key] = UsageStats(launchCount = count, lastLaunchedAtMillis = timestamp)
        }
        return map
    }

    fun parseLongKeyed(rawSet: Set<String>?): Map<Long, UsageStats> {
        if (rawSet.isNullOrEmpty()) return emptyMap()
        val longMap = LinkedHashMap<Long, UsageStats>(rawSet.size)
        forEachParsedEntry(rawSet) { key, count, timestamp ->
            val id = key.toLongOrNull() ?: return@forEachParsedEntry
            longMap[id] = UsageStats(launchCount = count, lastLaunchedAtMillis = timestamp)
        }
        return longMap
    }

    fun record(
        currentSet: Set<String>?,
        itemKey: String,
        timestamp: Long,
        maxEntries: Int = MAX_ENTRIES,
    ): Set<String> {
        val usageMap = HashMap<String, UsageStats>((currentSet?.size ?: 0) + 1)
        if (!currentSet.isNullOrEmpty()) {
            forEachParsedEntry(currentSet) { key, count, ts ->
                usageMap[key] = UsageStats(launchCount = count, lastLaunchedAtMillis = ts)
            }
        }

        val existing = usageMap[itemKey]
        val newCount = (existing?.launchCount ?: 0) + 1
        usageMap[itemKey] = UsageStats(launchCount = newCount, lastLaunchedAtMillis = timestamp)

        // Cap to most recently launched entries (drop oldest by timestamp)
        val topEntries =
            if (usageMap.size > maxEntries) {
                usageMap.entries
                    .sortedByDescending { it.value.lastLaunchedAtMillis }
                    .take(maxEntries)
            } else {
                usageMap.entries
            }

        val newSet = HashSet<String>(topEntries.size)
        for (entry in topEntries) {
            newSet.add(formatEntry(entry.key, entry.value))
        }
        return newSet
    }

    private inline fun forEachParsedEntry(
        rawSet: Set<String>,
        onEntry: (key: String, count: Int, timestamp: Long) -> Unit,
    ) {
        for (entry in rawSet) {
            val lastColon = entry.lastIndexOf(':')
            if (lastColon <= 0) continue
            val secondLastColon = entry.lastIndexOf(':', lastColon - 1)
            if (secondLastColon <= 0) continue
            val key = entry.substring(0, secondLastColon)
            val count = entry.substring(secondLastColon + 1, lastColon).toIntOrNull() ?: continue
            val timestamp = entry.substring(lastColon + 1).toLongOrNull() ?: continue
            onEntry(key, count, timestamp)
        }
    }

    private fun formatEntry(
        key: String,
        stats: UsageStats,
    ): String = "$key:${stats.launchCount}:${stats.lastLaunchedAtMillis}"
}
