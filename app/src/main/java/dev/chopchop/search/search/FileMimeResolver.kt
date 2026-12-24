package dev.chopchop.search.search

import android.webkit.MimeTypeMap
import java.util.Locale

internal object FileMimeResolver {
    const val MIME_APK = "application/vnd.android.package-archive"
    private const val MIME_OCTET_STREAM = "application/octet-stream"
    private const val MIME_WILDCARD = "*/*"

    private val EXTENSION_MIME_MAP =
        mapOf(
            "zip" to "application/zip",
            "rar" to "application/vnd.rar",
            "7z" to "application/x-7z-compressed",
            "tar" to "application/x-tar",
            "gz" to "application/gzip",
            "tgz" to "application/gzip",
            "epub" to "application/epub+zip",
            "pdf" to "application/pdf",
            "csv" to "text/csv",
            "tsv" to "text/tab-separated-values",
            "json" to "application/json",
            "xml" to "text/xml",
            "ics" to "text/calendar",
            "vcf" to "text/x-vcard",
            "html" to "text/html",
            "htm" to "text/html",
            "doc" to "application/msword",
            "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "xls" to "application/vnd.ms-excel",
            "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "ppt" to "application/vnd.ms-powerpoint",
            "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "txt" to "text/plain",
            "md" to "text/plain",
            "markdown" to "text/plain",
            "log" to "text/plain",
            "ini" to "text/plain",
            "conf" to "text/plain",
            "cfg" to "text/plain",
            "yaml" to "text/plain",
            "yml" to "text/plain",
            "toml" to "text/plain",
            "properties" to "text/plain",
            "sh" to "text/plain",
            "kt" to "text/plain",
            "kts" to "text/plain",
            "java" to "text/plain",
            "py" to "text/plain",
            "js" to "text/plain",
            "ts" to "text/plain",
            "css" to "text/plain",
            "sql" to "text/plain",
            "c" to "text/plain",
            "cpp" to "text/plain",
            "h" to "text/plain",
            "rs" to "text/plain",
            "go" to "text/plain",
        )

    fun resolveMimeType(
        displayName: String,
        rawMimeType: String,
    ): String {
        val ext = displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (ext == "apk") return MIME_APK

        val trimmedRaw = rawMimeType.trim()
        val isUnresolved =
            trimmedRaw.isBlank() ||
                trimmedRaw.equals(MIME_OCTET_STREAM, ignoreCase = true) ||
                trimmedRaw == MIME_WILDCARD
        if (!isUnresolved) return trimmedRaw

        if (ext.isNotEmpty()) {
            EXTENSION_MIME_MAP[ext]?.let { return it }
            MimeTypeMap
                .getSingleton()
                .getMimeTypeFromExtension(ext)
                ?.takeIf { it.isNotBlank() }
                ?.let { return it }
        }
        return MIME_WILDCARD
    }

    fun fallbackMimeTypes(primaryMime: String): List<String> {
        val normalized = primaryMime.trim().lowercase(Locale.ROOT)
        if (normalized.isBlank() || normalized == MIME_APK || normalized == MIME_WILDCARD) {
            return emptyList()
        }
        return when {
            normalized == "text/x-vcard" -> listOf("text/vcard", MIME_WILDCARD)
            normalized == "text/csv" ||
                normalized == "text/tab-separated-values" ||
                normalized == "application/json" ||
                normalized == "text/xml" ||
                normalized == "text/markdown" ||
                (normalized.startsWith("text/") && normalized != "text/plain") -> {
                listOf("text/plain", MIME_WILDCARD)
            }
            else -> listOf(MIME_WILDCARD)
        }
    }
}
