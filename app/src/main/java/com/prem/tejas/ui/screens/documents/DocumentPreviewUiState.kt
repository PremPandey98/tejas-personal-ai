package com.prem.tejas.ui.screens.documents

import androidx.compose.runtime.Immutable
import com.prem.tejas.data.documents.TextFormatKind
import com.prem.tejas.data.documents.TextPreviewError

@Immutable
data class DocumentPreviewUiState(
    val isLoading: Boolean = true,
    val documentId: Long? = null,
    val documentTitle: String = "",
    val fileExtension: String = "",
    val formatKind: TextFormatKind = TextFormatKind.PLAIN_TEXT,
    val rawText: String = "",
    val csvRows: List<List<String>> = emptyList(),
    val showCsvAsTable: Boolean = true,
    val totalBytes: Long = 0L,
    val previewBytes: Int = 0,
    val isTruncated: Boolean = false,
    val encodingLabel: String = "",
    val error: TextPreviewError? = null
)

