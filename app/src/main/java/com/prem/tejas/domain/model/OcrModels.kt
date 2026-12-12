package com.prem.tejas.domain.model

enum class OcrStatus(val label: String) {
    NOT_STARTED("Not Started"),
    QUEUED("Queued"),
    PROCESSING("Processing"),
    COMPLETED("Completed"),
    FAILED("Failed"),
    CANCELLED("Cancelled");

    val isActive: Boolean get() = this == QUEUED || this == PROCESSING
}

data class OcrPageResult(
    val id: Long = 0L,
    val documentId: Long,
    val pageNumber: Int,
    val recognizedText: String,
    val processedAtMillis: Long,
    val engineVersion: String
)

data class OcrDocumentSummary(
    val documentId: Long,
    val status: OcrStatus = OcrStatus.NOT_STARTED,
    val currentPage: Int = 0,
    val totalPages: Int = 0,
    val processedPages: Int = 0,
    val errorMessage: String? = null,
    val updatedAtMillis: Long = 0L,
    val engineVersion: String = ""
) {
    val progressPercent: Int
        get() = if (totalPages > 0) {
            ((processedPages.toFloat() / totalPages.toFloat()) * 100f).toInt().coerceIn(0, 100)
        } else {
            0
        }
}

