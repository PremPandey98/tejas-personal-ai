package com.prem.tejas.domain.model

sealed interface DocumentImportOutcome {
    data class Imported(val document: Document) : DocumentImportOutcome
    data class Duplicate(
        val existingDocument: Document,
        val attemptedFileName: String
    ) : DocumentImportOutcome
    data class UnsupportedFormat(
        val fileName: String,
        val extension: String
    ) : DocumentImportOutcome
    data class Failed(
        val fileName: String,
        val reason: String
    ) : DocumentImportOutcome
}

data class DocumentImportProgress(
    val totalFiles: Int,
    val completedFiles: Int,
    val currentFileName: String,
    val bytesCopied: Long,
    val totalBytes: Long?
)

