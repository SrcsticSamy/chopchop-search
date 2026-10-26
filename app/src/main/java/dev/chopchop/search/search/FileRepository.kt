package dev.chopchop.search.search

import kotlinx.coroutines.flow.StateFlow

/**
 * Repository interface contract for querying and opening indexed storage files.
 */
interface FileRepository {
    /**
     * Hot reactive stream of cached indexed storage files.
     */
    val files: StateFlow<List<FileItem>>

    /**
     * Dispatches an ACTION_VIEW intent to open the file in the user's preferred viewer.
     *
     * @param fileItem The file to open.
     * @return True if the intent was successfully dispatched; false otherwise.
     */
    fun openFile(fileItem: FileItem): Boolean

    /**
     * Triggers an asynchronous re-indexing sweep of device files.
     */
    fun refreshFiles()

    /**
     * Returns true if file access permission (MANAGE_EXTERNAL_STORAGE or READ_EXTERNAL_STORAGE) is granted.
     */
    fun hasFileAccess(): Boolean

    /**
     * Executes an on-demand deep search across all MediaStore entries and user directories
     * when the user taps "Load more / Search all files".
     */
    suspend fun searchMoreFiles(
        query: String,
        maxResults: Int = SearchConstants.MAX_DEEP_SEARCH_FILES,
    ): List<FileItem> = FileSearchFilter.filter(files.value, query, maxResults)
}
