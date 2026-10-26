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

/**
 * Concrete implementation of [FileRepository] indexing local storage and MediaStore.
 */
class DeviceFileRepository(
    private val context: Context,
    private val coroutineScope: CoroutineScope = CoroutineScope(Dispatchers.Default + SupervisorJob()),
) : FileRepository {
    private val _files = MutableStateFlow<List<FileItem>>(emptyList())
    override val files: StateFlow<List<FileItem>> = _files.asStateFlow()

    private var contentObserver: ContentObserver? = null

    init {
        runCatching {
            val observer =
                object : ContentObserver(Handler(Looper.getMainLooper())) {
                    override fun onChange(selfChange: Boolean) {
                        refreshFiles()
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
        coroutineScope.launch(Dispatchers.IO) {
            _files.value = queryFiles()
        }
    }

    private fun queryFiles(): List<FileItem> {
        val fileMap = mutableMapOf<String, FileItem>()

        // 1. MediaStore indexing (up to 2000 recent files)
        runCatching {
            val projection =
                arrayOf(
                    MediaStore.Files.FileColumns._ID,
                    MediaStore.Files.FileColumns.DISPLAY_NAME,
                    MediaStore.Files.FileColumns.DATA,
                    MediaStore.Files.FileColumns.MIME_TYPE,
                    MediaStore.Files.FileColumns.SIZE,
                )

            val sortOrder = "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"

            context.contentResolver
                .query(
                    MediaStore.Files.getContentUri("external"),
                    projection,
                    null,
                    null,
                    sortOrder,
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns._ID)
                    val nameIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.DISPLAY_NAME)
                    val dataIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                    val mimeIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.MIME_TYPE)
                    val sizeIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.SIZE)

                    var count = 0
                    while (cursor.moveToNext() && count < 2000) {
                        val id = if (idIdx >= 0) cursor.getLong(idIdx) else 0L
                        val path = if (dataIdx >= 0) cursor.getString(dataIdx) ?: "" else ""
                        val displayName = if (nameIdx >= 0) cursor.getString(nameIdx) ?: "" else ""
                        val mimeType = if (mimeIdx >= 0) cursor.getString(mimeIdx) ?: "" else ""
                        val size = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L

                        if (path.isNotBlank() && !displayName.startsWith(".") && size > 0) {
                            val file = File(path)
                            if (!file.isDirectory) {
                                val parent = file.parentFile?.name ?: ""
                                val contentUri = "${MediaStore.Files.getContentUri("external")}/$id"
                                fileMap[path] =
                                    FileItem(
                                        id = id,
                                        displayName = displayName.ifBlank { file.name },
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
        }

        // 2. Direct directory scan for Downloads & Documents if broad file access is granted
        if (hasFileAccess()) {
            val publicDirs =
                listOfNotNull(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
                )

            var scannedCount = 0
            val maxScanFiles = 1500

            for (dir in publicDirs) {
                if (scannedCount >= maxScanFiles) break
                if (dir.exists() && dir.isDirectory) {
                    scannedCount += scanDirectory(dir, depth = 0, maxDepth = 3, fileMap, maxScanFiles - scannedCount)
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
            if (file.name.startsWith(".")) continue

            if (file.isDirectory) {
                added += scanDirectory(file, depth + 1, maxDepth, outMap, budget - added)
            } else if (file.isFile && file.length() > 0) {
                val path = file.absolutePath
                if (!outMap.containsKey(path)) {
                    val ext = file.extension
                    val resolvedMime =
                        android.webkit.MimeTypeMap
                            .getSingleton()
                            .getMimeTypeFromExtension(ext) ?: ""
                    outMap[path] =
                        FileItem(
                            id = file.hashCode().toLong(),
                            displayName = file.name,
                            path = path,
                            mimeType = resolvedMime,
                            sizeBytes = file.length(),
                            parentDirectory = file.parentFile?.name ?: "",
                        )
                    added++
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
}
