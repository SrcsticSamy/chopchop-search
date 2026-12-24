package dev.chopchop.search.search

import android.webkit.MimeTypeMap
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File

private val SCAN_WHITESPACE_REGEX = Regex("\\s+")

internal object FileDirectoryScanner {
    suspend fun scanDirectories(
        dirs: List<File>,
        maxDepth: Int,
        outMap: MutableMap<String, FileItem>,
        maxFiles: Int,
        nameFilter: String? = null,
    ): Int {
        val nameTokens =
            nameFilter
                ?.trim()
                ?.split(SCAN_WHITESPACE_REGEX)
                ?.filter { it.isNotEmpty() }
                .orEmpty()

        var addedTotal = 0
        for (dir in dirs) {
            if (addedTotal >= maxFiles) break
            if (dir.exists() && dir.isDirectory) {
                addedTotal +=
                    scanDirectory(
                        dir = dir,
                        depth = 0,
                        maxDepth = maxDepth,
                        outMap = outMap,
                        budget = maxFiles - addedTotal,
                        nameTokens = nameTokens,
                    )
            }
        }
        return addedTotal
    }

    private suspend fun scanDirectory(
        dir: File,
        depth: Int,
        maxDepth: Int,
        outMap: MutableMap<String, FileItem>,
        budget: Int,
        nameTokens: List<String>,
    ): Int {
        currentCoroutineContext().ensureActive()
        if (depth > maxDepth || budget <= 0) return 0
        var added = 0

        val children = dir.listFiles() ?: return 0
        for (file in children) {
            currentCoroutineContext().ensureActive()
            if (added >= budget) break
            val name = file.name
            if (name.startsWith(".")) continue

            if (file.isDirectory) {
                added += scanDirectory(file, depth + 1, maxDepth, outMap, budget - added, nameTokens)
            } else {
                if (nameTokens.isNotEmpty() && !nameTokens.all { name.contains(it, ignoreCase = true) }) {
                    continue
                }
                val path = file.absolutePath
                if (!outMap.containsKey(path)) {
                    val length = file.length()
                    if (length > 0L) {
                        val ext = name.substringAfterLast('.', "").lowercase()
                        val resolvedMime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: ""
                        outMap[path] =
                            FileItem(
                                id = path.hashCode().toLong(),
                                displayName = name,
                                path = path,
                                mimeType = resolvedMime,
                                sizeBytes = length,
                                parentDirectory = dir.name,
                            )
                        added++
                    }
                }
            }
        }
        return added
    }
}
