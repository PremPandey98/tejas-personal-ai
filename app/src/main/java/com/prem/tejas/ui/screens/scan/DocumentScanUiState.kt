package com.prem.tejas.ui.screens.scan

import androidx.compose.runtime.Immutable
import com.prem.tejas.domain.model.DocumentCategory

@Immutable
data class ScannedPageItem(
    val id: String,
    val filePath: String,
    val rotationDegrees: Int = 0,
    val enhanceContrast: Boolean = false
)

@Immutable
data class DocumentScanUiState(
    val pages: List<ScannedPageItem> = emptyList(),
    val selectedPageIndex: Int = 0,
    val isReviewMode: Boolean = false,
    val retakingPageIndex: Int? = null,
    val documentTitle: String = "",
    val selectedCategory: DocumentCategory = DocumentCategory.PERSONAL,
    val isCapturing: Boolean = false,
    val isSaving: Boolean = false,
    val errorMessage: String? = null
)

sealed interface DocumentScanEvent {
    data class ShowMessage(val message: String) : DocumentScanEvent
    data class SavedToDocuments(val documentId: Long) : DocumentScanEvent
    data class SavedAndStartOcr(val documentId: Long) : DocumentScanEvent
}

