package dev.chopchop.search.search

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import dev.chopchop.search.diagnostics.DiagnosticsLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

private const val TAG = "DeviceFileRepo"
private val WHITESPACE_SPLIT_REGEX = Regex("\\s+")

/**
 * Builds an escaped SQLite `LIKE ... ESCAPE '\'` selection clause and arguments for whitespace-split tokens.
 */
internal fun buildMediaStoreLikeClause(rawQuery: String): Pair<String, Array<String>> {
    val trimmed = rawQuery.trim()
    if (trimmed.isEmpty()) return "" to emptyArray()

    val tokens = trimmed.split(WHITESPACE_SPLIT_REGEX).filter { it.isNotEmpty() }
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

/**
 * Local storage and MediaStore source adapter backing [SearchCatalog].
 *
 * Uses a two-tier architecture:
 * 1. Hot in-memory window (~1,100 recent files) for <1ms zero-I/O keystroke filtering.
 * 2. On-demand [searchMoreFiles] deep query across full MediaStore SQLite + user directories
 *    when the user taps "Load more / Search all files".
 */
internal class DeviceFileRepository(
    private val context: Context,
    private val coroutineScope: CoroutineScope = CoroutineScope(Dispatchers.Default + SupervisorJob()),
) : Closeable {
    private val _files = MutableStateFlow<List<FileItem>>(emptyList())
    val files: StateFlow<List<FileItem>> = _files.asStateFlow()

    private val dirtyVersion = AtomicInteger(1)

    @Volatile
    private var loadedVersion = 0
    private val isRefreshing = AtomicBoolean(false)

    @Volatile
    private var lastAccessGranted: Boolean = false
    private var contentObserver: ContentObserver? = null
    private var observerThread: HandlerThread? = null

    init {
        val thread = HandlerThread("device-file-observer").apply { start() }
        try {
            val handler = Handler(thread.looper)
            val observer =
                object : ContentObserver(handler) {
                    override fun onChange(selfChange: Boolean) {
                        dirtyVersion.incrementAndGet()
                    }
                }
            context.contentResolver.registerContentObserver(
                MediaStore.Files.getContentUri("external"),
                true,
                observer,
            )
            observerThread = thread
            contentObserver = observer
        } catch (e: Exception) {
            DiagnosticsLogger.warn(TAG, "Failed to register file observer: ${e.message}")
            runCatching { thread.quitSafely() }
        }
    }

    fun hasFileAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE,
            ) == PackageManager.PERMISSION_GRANTED
        }

    fun isDirty(): Boolean =
        loadedVersion != dirtyVersion.get() ||
            (_files.value.isEmpty() && hasFileAccess()) ||
            (hasFileAccess() != lastAccessGranted)

    fun refreshFiles(force: Boolean = false) {
        val currentAccess = hasFileAccess()
        val targetVersion = dirtyVersion.get()
        if (!force && loadedVersion == targetVersion && _files.value.isNotEmpty() && currentAccess == lastAccessGranted) {
            return
        }
        if (!isRefreshing.compareAndSet(false, true)) return

        coroutineScope.launch(Dispatchers.IO) {
            try {
                val queryVersion = dirtyVersion.get()
                val queried = queryHotFiles(currentAccess)
                lastAccessGranted = currentAccess
                _files.value = queried
                loadedVersion = queryVersion
            } catch (e: CancellationException) {
                throw e
            } catch (e: SecurityException) {
                DiagnosticsLogger.warn(TAG, "Hot file MediaStore query blocked: ${e.message}")
            } catch (e: Exception) {
                DiagnosticsLogger.error(TAG, "Hot file MediaStore query failed", e)
            } finally {
                isRefreshing.set(false)
            }
        }
    }

    suspend fun searchMoreFiles(
        query: String,
        maxResults: Int = SearchEngine.MAX_DEEP_SEARCH_FILES,
    ): List<FileItem> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@withContext emptyList()

            val combinedMap = LinkedHashMap<String, FileItem>(512)
            for (item in _files.value) {
                combinedMap[item.path] = item
            }

            // 1. Indexed SQLite LIKE query across all of MediaStore
            runCatching {
                val projection =
                    arrayOf(
                        MediaStore.Files.FileColumns._ID,
                        MediaStore.Files.FileColumns.DISPLAY_NAME,
                        MediaStore.Files.FileColumns.DATA,
                        MediaStore.Files.FileColumns.MIME_TYPE,
                        MediaStore.Files.FileColumns.SIZE,
                    )
                val (likeClause, selectionArgs) = buildMediaStoreLikeClause(trimmed)
                val selection = "${MediaStore.Files.FileColumns.SIZE} > 0 AND $likeClause"
                val sortOrder = "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"
                val externalUri = MediaStore.Files.getContentUri("external")

                val queryArgs =
                    Bundle().apply {
                        putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                        putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, selectionArgs)
                        putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, sortOrder)
                        putInt(ContentResolver.QUERY_ARG_LIMIT, 250)
                    }

                context.contentResolver
                    .query(
                        externalUri,
                        projection,
                        queryArgs,
                        null,
                    )?.use { cursor ->
                        val idIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns._ID)
                        val nameIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.DISPLAY_NAME)
                        val dataIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                        val mimeIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.MIME_TYPE)
                        val sizeIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.SIZE)

                        var count = 0
                        while (cursor.moveToNext() && count < 250) {
                            if (count and 63 == 0) {
                                currentCoroutineContext().ensureActive()
                            }
                            val path = if (dataIdx >= 0) cursor.getString(dataIdx) ?: "" else ""
                            if (path.isBlank() || path.contains("/.")) continue

                            val rawName = if (nameIdx >= 0) cursor.getString(nameIdx) ?: "" else ""
                            val displayName = rawName.ifBlank { path.substringAfterLast('/') }
                            if (displayName.isBlank() || displayName.startsWith(".")) continue

                            val id = if (idIdx >= 0) cursor.getLong(idIdx) else 0L
                            val mimeType = if (mimeIdx >= 0) cursor.getString(mimeIdx) ?: "" else ""
                            val size = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L
                            val parent = path.substringBeforeLast('/', "").substringAfterLast('/')

                            combinedMap[path] =
                                FileItem(
                                    id = id,
                                    displayName = displayName,
                                    path = path,
                                    mimeType = mimeType,
                                    sizeBytes = size,
                                    parentDirectory = parent,
                                    contentUri = if (id > 0L) "$externalUri/$id" else null,
                                )
                            count++
                        }
                    }
            }.onFailure { e ->
                if (e is CancellationException) throw e
                if (e is SecurityException) {
                    DiagnosticsLogger.warn(TAG, "Deep file MediaStore query blocked: ${e.message}")
                } else {
                    DiagnosticsLogger.error(TAG, "Deep file MediaStore query failed", e)
                }
            }

            // 2. Deep directory walk across all standard user folders if broad access is granted
            if (hasFileAccess()) {
                val deepDirs =
                    listOfNotNull(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM),
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                    )
                var matchedCount = 0
                val maxDeepMatches = 250
                for (dir in deepDirs) {
                    if (matchedCount >= maxDeepMatches) break
                    if (dir.exists() && dir.isDirectory) {
                        matchedCount +=
                            scanDirectory(
                                dir = dir,
                                depth = 0,
                                maxDepth = 5,
                                outMap = combinedMap,
                                budget = maxDeepMatches - matchedCount,
                                nameFilter = trimmed,
                            )
                    }
                }
            }

            SearchEngine.filterFiles(
                files = combinedMap.values.toList(),
                query = trimmed,
                maxResults = maxResults,
            )
        }

    private suspend fun queryHotFiles(hasBroadAccess: Boolean): List<FileItem> {
        val fileMap = LinkedHashMap<String, FileItem>(1024)

        val projection =
            arrayOf(
                MediaStore.Files.FileColumns._ID,
                MediaStore.Files.FileColumns.DISPLAY_NAME,
                MediaStore.Files.FileColumns.DATA,
                MediaStore.Files.FileColumns.MIME_TYPE,
                MediaStore.Files.FileColumns.SIZE,
            )

        val selection = "${MediaStore.Files.FileColumns.SIZE} > 0"
        val sortOrder = "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"
        val externalUri = MediaStore.Files.getContentUri("external")

        val queryArgs =
            Bundle().apply {
                putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, sortOrder)
                putInt(ContentResolver.QUERY_ARG_LIMIT, 800)
            }

        context.contentResolver
            .query(
                externalUri,
                projection,
                queryArgs,
                null,
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns._ID)
                val nameIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val dataIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                val mimeIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.MIME_TYPE)
                val sizeIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.SIZE)

                var count = 0
                while (cursor.moveToNext() && count < 800) {
                    if (count and 63 == 0) {
                        currentCoroutineContext().ensureActive()
                    }
                    val path = if (dataIdx >= 0) cursor.getString(dataIdx) ?: "" else ""
                    if (path.isBlank() || path.contains("/.")) continue

                    val rawName = if (nameIdx >= 0) cursor.getString(nameIdx) ?: "" else ""
                    val displayName = rawName.ifBlank { path.substringAfterLast('/') }
                    if (displayName.isBlank() || displayName.startsWith(".")) continue

                    val id = if (idIdx >= 0) cursor.getLong(idIdx) else 0L
                    val mimeType = if (mimeIdx >= 0) cursor.getString(mimeIdx) ?: "" else ""
                    val size = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L
                    val parent = path.substringBeforeLast('/', "").substringAfterLast('/')

                    fileMap[path] =
                        FileItem(
                            id = id,
                            displayName = displayName,
                            path = path,
                            mimeType = mimeType,
                            sizeBytes = size,
                            parentDirectory = parent,
                            contentUri = if (id > 0L) "$externalUri/$id" else null,
                        )
                    count++
                }
            }

        if (hasBroadAccess) {
            val publicDirs =
                listOfNotNull(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
                )

            var scannedCount = 0
            val maxScanFiles = 300

            for (dir in publicDirs) {
                if (scannedCount >= maxScanFiles) break
                if (dir.exists() && dir.isDirectory) {
                    scannedCount +=
                        scanDirectory(
                            dir = dir,
                            depth = 0,
                            maxDepth = 3,
                            outMap = fileMap,
                            budget = maxScanFiles - scannedCount,
                        )
                }
            }
        }

        return fileMap.values.toList()
    }

    private suspend fun scanDirectory(
        dir: File,
        depth: Int,
        maxDepth: Int,
        outMap: MutableMap<String, FileItem>,
        budget: Int,
        nameFilter: String? = null,
    ): Int {
        currentCoroutineContext().ensureActive()
        if (depth > maxDepth || budget <= 0) return 0
        var added = 0
        val nameTokens =
            nameFilter
                ?.trim()
                ?.split(WHITESPACE_SPLIT_REGEX)
                ?.filter { it.isNotEmpty() }
                .orEmpty()

        val children = dir.listFiles() ?: return 0
        for (file in children) {
            currentCoroutineContext().ensureActive()
            if (added >= budget) break
            val name = file.name
            if (name.startsWith(".")) continue

            if (file.isDirectory) {
                added += scanDirectory(file, depth + 1, maxDepth, outMap, budget - added, nameFilter)
            } else {
                if (nameTokens.isNotEmpty() && !nameTokens.all { name.contains(it, ignoreCase = true) }) {
                    continue
                }
                val path = file.absolutePath
                if (!outMap.containsKey(path)) {
                    val length = file.length()
                    if (length > 0L) {
                        val ext = name.substringAfterLast('.', "").lowercase()
                        val resolvedMime =
                            android.webkit.MimeTypeMap
                                .getSingleton()
                                .getMimeTypeFromExtension(ext) ?: ""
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

    fun openFile(fileItem: FileItem): Boolean =
        runCatching {
            val uri: Uri =
                runCatching {
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        File(fileItem.path),
                    )
                }.getOrNull() ?: fileItem.contentUri?.let { Uri.parse(it) }
                    ?: return false

            val mimeType = fileItem.mimeType.ifBlank { "*/*" }
            val intent =
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, mimeType)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            context.startActivity(intent)
            true
        }.onFailure { e ->
            DiagnosticsLogger.warn(TAG, "Failed opening file ${fileItem.displayName}: ${e.message}")
        }.getOrDefault(false)

    fun unregister() {
        contentObserver?.let { observer ->
            runCatching {
                context.contentResolver.unregisterContentObserver(observer)
            }
            contentObserver = null
        }
        observerThread?.let { thread ->
            runCatching { thread.quitSafely() }
            observerThread = null
        }
    }

    override fun close() = unregister()
}
