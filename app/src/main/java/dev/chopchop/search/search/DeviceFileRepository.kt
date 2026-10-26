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
import android.os.Looper
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Concrete implementation of [FileRepository] indexing local storage and MediaStore.
 *
 * Uses a process-wide singleton cache and lazy [ContentObserver] invalidation so background
 * file changes consume 0% CPU/battery until the search overlay is opened.
 */
class DeviceFileRepository(
    private val context: Context,
    private val coroutineScope: CoroutineScope = CoroutineScope(Dispatchers.Default + SupervisorJob()),
) : FileRepository {
    private val _files = MutableStateFlow<List<FileItem>>(emptyList())
    override val files: StateFlow<List<FileItem>> = _files.asStateFlow()

    private val isDirty = AtomicBoolean(true)
    private val isRefreshing = AtomicBoolean(false)
    private var lastAccessGranted: Boolean = false
    private var contentObserver: ContentObserver? = null

    init {
        runCatching {
            val observer =
                object : ContentObserver(Handler(Looper.getMainLooper())) {
                    override fun onChange(selfChange: Boolean) {
                        isDirty.set(true)
                    }
                }
            context.contentResolver.registerContentObserver(
                MediaStore.Files.getContentUri("external"),
                true,
                observer,
            )
            contentObserver = observer
        }
        refreshFiles()
    }

    override fun hasFileAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE,
            ) == PackageManager.PERMISSION_GRANTED
        }

    override fun refreshFiles() {
        val currentAccess = hasFileAccess()
        if (!isDirty.get() && _files.value.isNotEmpty() && currentAccess == lastAccessGranted) {
            return
        }
        if (!isRefreshing.compareAndSet(false, true)) return

        coroutineScope.launch(Dispatchers.IO) {
            try {
                lastAccessGranted = currentAccess
                isDirty.set(false)
                _files.value = queryFiles(currentAccess)
            } finally {
                isRefreshing.set(false)
            }
        }
    }

    private fun queryFiles(hasBroadAccess: Boolean): List<FileItem> {
        val fileMap = LinkedHashMap<String, FileItem>(512)

        runCatching {
            val projection =
                arrayOf(
                    MediaStore.Files.FileColumns._ID,
                    MediaStore.Files.FileColumns.DISPLAY_NAME,
                    MediaStore.Files.FileColumns.DATA,
                    MediaStore.Files.FileColumns.MIME_TYPE,
                    MediaStore.Files.FileColumns.SIZE,
                )

            val selection =
                "${MediaStore.Files.FileColumns.SIZE} > 0 AND " +
                    "${MediaStore.Files.FileColumns.MIME_TYPE} IS NOT NULL"
            val sortOrder = "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"
            val externalUri = MediaStore.Files.getContentUri("external")

            context.contentResolver
                .query(
                    externalUri,
                    projection,
                    selection,
                    null,
                    sortOrder,
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns._ID)
                    val nameIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.DISPLAY_NAME)
                    val dataIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                    val mimeIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.MIME_TYPE)
                    val sizeIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.SIZE)

                    var count = 0
                    while (cursor.moveToNext() && count < 400) {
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
                                contentUri = "$externalUri/$id",
                            )
                        count++
                    }
                }
        }

        if (hasBroadAccess) {
            val publicDirs =
                listOfNotNull(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
                )

            var scannedCount = 0
            val maxScanFiles = 200

            for (dir in publicDirs) {
                if (scannedCount >= maxScanFiles) break
                if (dir.exists() && dir.isDirectory) {
                    scannedCount +=
                        scanDirectory(
                            dir = dir,
                            depth = 0,
                            maxDepth = 2,
                            outMap = fileMap,
                            budget = maxScanFiles - scannedCount,
                        )
                }
            }
        }

        return fileMap.values.toList()
    }

    private fun scanDirectory(
        dir: File,
        depth: Int,
        maxDepth: Int,
        outMap: MutableMap<String, FileItem>,
        budget: Int,
    ): Int {
        if (depth > maxDepth || budget <= 0) return 0
        var added = 0

        val children = dir.listFiles() ?: return 0
        for (file in children) {
            if (added >= budget) break
            val name = file.name
            if (name.startsWith(".")) continue

            if (file.isDirectory) {
                added += scanDirectory(file, depth + 1, maxDepth, outMap, budget - added)
            } else {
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

    override fun openFile(fileItem: FileItem): Boolean =
        runCatching {
            val uri: Uri =
                runCatching {
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        File(fileItem.path),
                    )
                }.getOrNull() ?: fileItem.contentUri?.let { Uri.parse(it) }
                    ?: Uri.fromFile(File(fileItem.path))

            val mimeType = fileItem.mimeType.ifBlank { "*/*" }
            val intent =
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, mimeType)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            context.startActivity(intent)
            true
        }.getOrDefault(false)

    fun unregister() {
        contentObserver?.let { observer ->
            runCatching {
                context.contentResolver.unregisterContentObserver(observer)
            }
            contentObserver = null
        }
    }

    companion object {
        @Volatile
        private var instance: DeviceFileRepository? = null

        fun getInstance(context: Context): DeviceFileRepository =
            instance ?: synchronized(this) {
                instance ?: DeviceFileRepository(context.applicationContext).also { instance = it }
            }
    }
}
