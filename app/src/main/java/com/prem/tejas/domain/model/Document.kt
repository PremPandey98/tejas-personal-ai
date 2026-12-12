package com.prem.tejas.domain.model

data class Document(
    val id: Long = 0L,
    val title: String,
    val originalFileName: String,
    val mimeType: String,
    val fileExtension: String,
    val category: DocumentCategory = DocumentCategory.OTHER,
    val fileSizeBytes: Long,
    val sha256Hash: String,
    val localFilePath: String,
    val sourceDisplayName: String?,
    val importedAtMillis: Long,
    val updatedAtMillis: Long,
    val isFileMissing: Boolean = false
)

