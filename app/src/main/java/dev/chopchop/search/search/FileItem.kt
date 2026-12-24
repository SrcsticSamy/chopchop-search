package dev.chopchop.search.search

import java.util.Locale

/**
 * Categorical file type classification for search result icons and styling.
 */
enum class FileType {
    PDF,
    DOCUMENT,
    IMAGE,
    AUDIO,
    VIDEO,
    CODE,
    ARCHIVE,
    OTHER,
}

/**
 * Resolves the [FileType] based on file extension and MIME type.
 */
fun resolveFileType(
    displayName: String,
    mimeType: String,
): FileType {
    val lowerName = displayName.lowercase(Locale.ROOT)
    val lowerMime = mimeType.lowercase(Locale.ROOT)

    return when {
        lowerMime == "application/pdf" || lowerName.endsWith(".pdf") -> FileType.PDF
        lowerMime.startsWith("image/") ||
            lowerName.endsWith(".png") ||
            lowerName.endsWith(".jpg") ||
            lowerName.endsWith(".jpeg") ||
            lowerName.endsWith(".webp") ||
            lowerName.endsWith(".gif") -> FileType.IMAGE
        lowerMime.startsWith("audio/") ||
            lowerName.endsWith(".mp3") ||
            lowerName.endsWith(".wav") ||
            lowerName.endsWith(".flac") ||
            lowerName.endsWith(".m4a") -> FileType.AUDIO
        lowerMime.startsWith("video/") ||
            lowerName.endsWith(".mp4") ||
            lowerName.endsWith(".mkv") ||
            lowerName.endsWith(".mov") -> FileType.VIDEO
        lowerName.endsWith(".kt") ||
            lowerName.endsWith(".java") ||
            lowerName.endsWith(".js") ||
            lowerName.endsWith(".ts") ||
            lowerName.endsWith(".py") ||
            lowerName.endsWith(".json") ||
            lowerName.endsWith(".xml") ||
            lowerName.endsWith(".html") ||
            lowerName.endsWith(".css") ||
            lowerName.endsWith(".sh") -> FileType.CODE
        lowerName.endsWith(".doc") ||
            lowerName.endsWith(".docx") ||
            lowerName.endsWith(".txt") ||
            lowerName.endsWith(".md") ||
            lowerName.endsWith(".rtf") ||
            lowerName.endsWith(".xls") ||
            lowerName.endsWith(".xlsx") ||
            lowerName.endsWith(".ppt") ||
            lowerName.endsWith(".pptx") ||
            lowerMime.startsWith("text/") ||
            lowerMime.contains("word") ||
            lowerMime.contains("spreadsheet") ||
            lowerMime.contains("presentation") -> FileType.DOCUMENT
        lowerName.endsWith(".zip") ||
            lowerName.endsWith(".tar") ||
            lowerName.endsWith(".gz") ||
            lowerName.endsWith(".7z") ||
            lowerName.endsWith(".rar") ||
            lowerMime.contains("zip") ||
            lowerMime.contains("tar") ||
            lowerMime.contains("compressed") -> FileType.ARCHIVE
        else -> FileType.OTHER
    }
}

/**
 * Formats a byte size into human-readable B, KB, or MB string representation.
 */
fun formatFileSize(bytes: Long): String =
    when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }

/**
 * Immutable domain model representing an indexed file on storage.
 */
data class FileItem(
    val id: Long,
    val displayName: String,
    val path: String,
    val mimeType: String,
    val sizeBytes: Long,
    val parentDirectory: String,
    val fileType: FileType = resolveFileType(displayName, mimeType),
    val contentUri: String? = null,
) {
    internal val preparedDisplayName: PreparedTarget by lazy(LazyThreadSafetyMode.PUBLICATION) {
        PreparedTarget.from(displayName)
    }
}
