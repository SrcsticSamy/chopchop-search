package dev.chopchop.search.data

internal object UsageStatsSerializer {
    const val MAX_ENTRIES = 100

    fun parse(rawSet: Set<String>?): Map<String, UsageStats> {
        if (rawSet.isNullOrEmpty()) return emptyMap()
        val map = LinkedHashMap<String, UsageStats>(rawSet.size)
        for (entry in rawSet) {
            val parsed = parseEntry(entry) ?: continue
            map[parsed.first] = parsed.second
        }
        return map
    }

    fun parseLongKeyed(rawSet: Set<String>?): Map<Long, UsageStats> {
        val stringMap = parse(rawSet)
        if (stringMap.isEmpty()) return emptyMap()
        val longMap = LinkedHashMap<Long, UsageStats>(stringMap.size)
        for ((key, stats) in stringMap) {
            val id = key.toLongOrNull() ?: continue
            longMap[id] = stats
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
            for (entry in currentSet) {
                val parsed = parseEntry(entry) ?: continue
                usageMap[parsed.first] = parsed.second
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

    private fun parseEntry(entry: String): Pair<String, UsageStats>? {
        val lastColon = entry.lastIndexOf(':')
        if (lastColon <= 0) return null
        val secondLastColon = entry.lastIndexOf(':', lastColon - 1)
        if (secondLastColon <= 0) return null
        val key = entry.substring(0, secondLastColon)
        val count = entry.substring(secondLastColon + 1, lastColon).toIntOrNull() ?: return null
        val timestamp = entry.substring(lastColon + 1).toLongOrNull() ?: return null
        return key to UsageStats(launchCount = count, lastLaunchedAtMillis = timestamp)
    }

    private fun formatEntry(
        key: String,
        stats: UsageStats,
    ): String = "$key:${stats.launchCount}:${stats.lastLaunchedAtMillis}"
}
