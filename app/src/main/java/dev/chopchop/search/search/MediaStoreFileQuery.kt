package dev.chopchop.search.search

import android.content.ContentResolver
import android.content.ContentUris
import android.os.Bundle
import android.provider.MediaStore
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

private val MEDIA_STORE_WHITESPACE_REGEX = Regex("\\s+")

/**
 * Builds an escaped SQLite `LIKE ... ESCAPE '\'` selection clause and arguments for whitespace-split tokens.
 */
internal fun buildMediaStoreLikeClause(rawQuery: String): Pair<String, Array<String>> {
    val trimmed = rawQuery.trim()
    if (trimmed.isEmpty()) return "" to emptyArray()

    val tokens = trimmed.split(MEDIA_STORE_WHITESPACE_REGEX).filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return "" to emptyArray()

    val clause =
        tokens.joinToString(separator = " AND ") {
            "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ? ESCAPE '\\'"
        }
    val args =
        tokens
            .map { token ->
                val escaped =
                    token
                        .replace("\\", "\\\\")
                        .replace("%", "\\%")
                        .replace("_", "\\_")
                "%$escaped%"
            }.toTypedArray()

    return clause to args
}

internal object MediaStoreFileQuery {
    const val HOT_QUERY_LIMIT = 800
    const val DEEP_QUERY_LIMIT = 250
    private const val CANCELLATION_CHECK_MASK = 63

    private val FILE_PROJECTION =
        arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.DATA,
            MediaStore.Files.FileColumns.MIME_TYPE,
            MediaStore.Files.FileColumns.SIZE,
        )

    private const val BASE_SELECTION = "${MediaStore.Files.FileColumns.SIZE} > 0"
    private const val SORT_ORDER = "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"

    suspend fun queryHotFiles(
        contentResolver: ContentResolver,
        outMap: MutableMap<String, FileItem>,
        limit: Int = HOT_QUERY_LIMIT,
    ) {
        queryIntoMap(
            contentResolver = contentResolver,
            selection = BASE_SELECTION,
            selectionArgs = null,
            limit = limit,
            outMap = outMap,
        )
    }

    suspend fun queryDeepFiles(
        contentResolver: ContentResolver,
        query: String,
        outMap: MutableMap<String, FileItem>,
        limit: Int = DEEP_QUERY_LIMIT,
    ) {
        val (likeClause, selectionArgs) = buildMediaStoreLikeClause(query)
        val selection = if (likeClause.isEmpty()) BASE_SELECTION else "$BASE_SELECTION AND $likeClause"
        queryIntoMap(
            contentResolver = contentResolver,
            selection = selection,
            selectionArgs = selectionArgs.takeIf { it.isNotEmpty() },
            limit = limit,
            outMap = outMap,
        )
    }

    private suspend fun queryIntoMap(
        contentResolver: ContentResolver,
        selection: String,
        selectionArgs: Array<String>?,
        limit: Int,
        outMap: MutableMap<String, FileItem>,
    ) {
        val externalUri = MediaStore.Files.getContentUri("external")
        val queryArgs =
            Bundle().apply {
                putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                if (selectionArgs != null) {
                    putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, selectionArgs)
                }
                putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, SORT_ORDER)
                putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
            }

        contentResolver
            .query(externalUri, FILE_PROJECTION, queryArgs, null)
            ?.use { cursor ->
                val idIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns._ID)
                val nameIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val dataIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                val mimeIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.MIME_TYPE)
                val sizeIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.SIZE)

                var count = 0
                while (cursor.moveToNext() && count < limit) {
                    if (count and CANCELLATION_CHECK_MASK == 0) {
                        currentCoroutineContext().ensureActive()
                    }
                    val path = if (dataIdx >= 0) cursor.getString(dataIdx) ?: "" else ""
                    if (path.isBlank() || path.contains("/.")) continue

                    val rawName = if (nameIdx >= 0) cursor.getString(nameIdx) ?: "" else ""
                    val displayName = rawName.ifBlank { path.substringAfterLast('/') }
                    if (displayName.isBlank() || displayName.startsWith(".")) continue

                    val id = if (idIdx >= 0) cursor.getLong(idIdx) else 0L
                    val rawMimeType = if (mimeIdx >= 0) cursor.getString(mimeIdx) ?: "" else ""
                    val mimeType = FileMimeResolver.resolveMimeType(displayName, rawMimeType)
                    val size = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L
                    val parent = path.substringBeforeLast('/', "").substringAfterLast('/')
                    val contentUri =
                        if (id > 0L) {
                            val baseUri =
                                when {
                                    mimeType.startsWith("image/") -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                                    mimeType.startsWith("video/") -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                                    mimeType.startsWith("audio/") -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                                    else -> externalUri
                                }
                            ContentUris.withAppendedId(baseUri, id).toString()
                        } else {
                            null
                        }

                    outMap[path] =
                        FileItem(
                            id = id,
                            displayName = displayName,
                            path = path,
                            mimeType = mimeType,
                            sizeBytes = size,
                            parentDirectory = parent,
                            contentUri = contentUri,
                        )
                    count++
                }
            }
    }
}
