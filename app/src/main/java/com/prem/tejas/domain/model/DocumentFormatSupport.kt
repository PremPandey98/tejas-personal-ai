package com.prem.tejas.domain.model

/**
 * Resolves supported document formats, MIME types, safe filenames, and readable sizes.
 */
object DocumentFormatSupport {

    private val extensionToMime: Map<String, String> = mapOf(
        "pdf" to "application/pdf",
        "doc" to "application/msword",
        "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "txt" to "text/plain",
        "rtf" to "application/rtf",
        "xls" to "application/vnd.ms-excel",
        "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "ppt" to "application/vnd.ms-powerpoint",
        "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "csv" to "text/csv"
    )

    private val mimeToExtension: Map<String, String> = mapOf(
        "application/pdf" to "pdf",
        "application/msword" to "doc",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document" to "docx",
        "text/plain" to "txt",
        "application/rtf" to "rtf",
        "text/rtf" to "rtf",
        "application/vnd.ms-excel" to "xls",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" to "xlsx",
        "application/vnd.ms-powerpoint" to "ppt",
        "application/vnd.openxmlformats-officedocument.presentationml.presentation" to "pptx",
        "text/csv" to "csv",
        "text/comma-separated-values" to "csv",
        "application/csv" to "csv"
    )

    val supportedExtensions: Set<String> = extensionToMime.keys

    val safPickerMimeTypes: Array<String> = arrayOf(
        "application/pdf",
        "application/msword",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "text/plain",
        "application/rtf",
        "text/rtf",
        "application/vnd.ms-excel",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "application/vnd.ms-powerpoint",
        "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "text/csv",
        "text/comma-separated-values",
        "application/octet-stream"
    )

    data class ResolvedFormat(
        val extension: String,
        val mimeType: String,
        val isSupported: Boolean
    )

    fun resolveFormat(displayName: String?, rawMimeType: String?): ResolvedFormat {
        val extFromName = extractExtension(displayName)
        val normalizedMime = rawMimeType?.trim()?.lowercase()?.takeIf {
            it.isNotEmpty() && it != "application/octet-stream" && it != "*/*"
        }

        val resolvedExt = when {
            extFromName in supportedExtensions -> extFromName
            normalizedMime != null && normalizedMime in mimeToExtension ->
                mimeToExtension.getValue(normalizedMime)
            extFromName.isNotEmpty() -> extFromName
            else -> ""
        }

        val isSupported = resolvedExt in supportedExtensions
        val resolvedMime = when {
            resolvedExt in extensionToMime &&
                (normalizedMime == null || normalizedMime == "application/octet-stream") ->
                extensionToMime.getValue(resolvedExt)
            normalizedMime != null && isSupported -> normalizedMime
            resolvedExt in extensionToMime -> extensionToMime.getValue(resolvedExt)
            else -> normalizedMime ?: "application/octet-stream"
        }

        return ResolvedFormat(
            extension = resolvedExt,
            mimeType = resolvedMime,
            isSupported = isSupported
        )
    }

    fun extractExtension(fileName: String?): String {
        val base = sanitizeDisplayName(fileName)
        val dotIndex = base.lastIndexOf('.')
        if (dotIndex <= 0 || dotIndex == base.lastIndex) return ""
        return base.substring(dotIndex + 1).lowercase()
    }

    fun sanitizeDisplayName(rawName: String?): String {
        val leaf = rawName
            .orEmpty()
            .replace('\\', '/')
            .substringAfterLast('/')
            .trim()
            .replace(Regex("[\\u0000-\\u001F]"), "")
        return leaf.ifEmpty { "document" }
    }

    fun defaultTitleFromFileName(fileName: String): String {
        val sanitized = sanitizeDisplayName(fileName)
        val dotIndex = sanitized.lastIndexOf('.')
        return if (dotIndex > 0) sanitized.substring(0, dotIndex).trim().ifEmpty { sanitized } else sanitized
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes < 0L) return "0 B"
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format("%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format("%.2f MB", mb)
        val gb = mb / 1024.0
        return String.format("%.2f GB", gb)
    }

    enum class OpenMode {
        PDF_VIEWER,
        TEXT_PREVIEW,
        EXTERNAL_VIEWER
    }

    private val textPreviewExtensions = setOf("txt", "csv", "rtf")

    fun resolveOpenMode(extension: String, mimeType: String): OpenMode {
        val cleanExt = extension.trim().lowercase()
        val cleanMime = mimeType.trim().lowercase()
        return when {
            cleanExt == "pdf" || cleanMime == "application/pdf" -> OpenMode.PDF_VIEWER
            cleanExt in textPreviewExtensions ||
                cleanMime == "text/plain" ||
                cleanMime == "text/csv" ||
                cleanMime == "text/comma-separated-values" ||
                cleanMime == "application/csv" ||
                cleanMime == "application/rtf" ||
                cleanMime == "text/rtf" -> OpenMode.TEXT_PREVIEW
            else -> OpenMode.EXTERNAL_VIEWER
        }
    }
}

