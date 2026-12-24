package dev.chopchop.search.search

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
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
private const val HOT_SCAN_MAX_DEPTH = 3
private const val HOT_SCAN_MAX_FILES = 300
private const val DEEP_SCAN_MAX_DEPTH = 5
private const val DEEP_SCAN_MAX_FILES = 250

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
                MediaStoreFileQuery.queryDeepFiles(
                    contentResolver = context.contentResolver,
                    query = trimmed,
                    outMap = combinedMap,
                )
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
                FileDirectoryScanner.scanDirectories(
                    dirs = deepDirs,
                    maxDepth = DEEP_SCAN_MAX_DEPTH,
                    outMap = combinedMap,
                    maxFiles = DEEP_SCAN_MAX_FILES,
                    nameFilter = trimmed,
                )
            }

            SearchEngine.filterFiles(
                files = combinedMap.values.toList(),
                query = trimmed,
                maxResults = maxResults,
            )
        }

    private suspend fun queryHotFiles(hasBroadAccess: Boolean): List<FileItem> {
        val fileMap = LinkedHashMap<String, FileItem>(1024)
        MediaStoreFileQuery.queryHotFiles(
            contentResolver = context.contentResolver,
            outMap = fileMap,
        )

        if (hasBroadAccess) {
            val publicDirs =
                listOfNotNull(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
                )
            FileDirectoryScanner.scanDirectories(
                dirs = publicDirs,
                maxDepth = HOT_SCAN_MAX_DEPTH,
                outMap = fileMap,
                maxFiles = HOT_SCAN_MAX_FILES,
            )
        }

        return fileMap.values.toList()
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
