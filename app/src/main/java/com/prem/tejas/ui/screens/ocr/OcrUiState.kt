package com.prem.tejas.ui.screens.ocr

import androidx.compose.runtime.Immutable
import com.prem.tejas.domain.model.Document
import com.prem.tejas.domain.model.OcrDocumentSummary
import com.prem.tejas.domain.model.OcrPageResult

@Immutable
data class PdfOcrOverviewItem(
    val document: Document,
    val summary: OcrDocumentSummary?
)

@Immutable
data class OcrUiState(
    val isLoading: Boolean = true,
    val selectedDocumentId: Long? = null,
    val document: Document? = null,
    val summary: OcrDocumentSummary? = null,
    val pages: List<OcrPageResult> = emptyList(),
    val pdfOverviewItems: List<PdfOcrOverviewItem> = emptyList(),
    val showPasswordDialog: Boolean = false,
    val passwordError: String? = null,
    val errorMessage: String? = null
)

sealed interface OcrUiEvent {
    data class ShowMessage(val message: String) : OcrUiEvent
}

