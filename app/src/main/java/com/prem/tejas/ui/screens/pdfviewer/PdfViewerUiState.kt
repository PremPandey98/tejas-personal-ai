package com.prem.tejas.ui.screens.pdfviewer

import androidx.compose.runtime.Immutable
import com.prem.tejas.data.pdf.PdfRenderedPage
import com.prem.tejas.domain.model.PdfFitMode
import com.prem.tejas.domain.model.PdfViewerError

@Immutable
data class PdfViewerUiState(
    val isLoading: Boolean = true,
    val documentId: Long? = null,
    val documentTitle: String = "",
    val currentPageIndex: Int = 0,
    val pageCount: Int = 0,
    val isPageRendering: Boolean = false,
    val renderedPage: PdfRenderedPage? = null,
    val fitMode: PdfFitMode = PdfFitMode.FIT_PAGE,
    val zoomScale: Float = 1f,
    val panOffsetX: Float = 0f,
    val panOffsetY: Float = 0f,
    val showGoToPageDialog: Boolean = false,
    val goToPageInput: String = "",
    val goToPageError: String? = null,
    val showPasswordDialog: Boolean = false,
    val isUnlockingPassword: Boolean = false,
    val passwordError: String? = null,
    val error: PdfViewerError? = null
) {
    val canGoPrevious: Boolean get() = currentPageIndex > 0 && pageCount > 0
    val canGoNext: Boolean get() = currentPageIndex < pageCount - 1
    val currentPageNumber: Int get() = if (pageCount > 0) currentPageIndex + 1 else 0
}

