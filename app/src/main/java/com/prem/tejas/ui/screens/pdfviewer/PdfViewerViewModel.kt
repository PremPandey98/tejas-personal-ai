package com.prem.tejas.ui.screens.pdfviewer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prem.tejas.data.pdf.PdfDocumentSession
import com.prem.tejas.data.pdf.PdfOpenResult
import com.prem.tejas.data.pdf.PdfPageMath
import com.prem.tejas.data.pdf.PdfRenderResult
import com.prem.tejas.data.pdf.PdfRendererEngine
import com.prem.tejas.domain.model.Document
import com.prem.tejas.domain.model.PdfFitMode
import com.prem.tejas.domain.model.PdfViewerError
import com.prem.tejas.domain.repository.DocumentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PdfViewerViewModel @Inject constructor(
    private val documentRepository: DocumentRepository,
    private val pdfRendererEngine: PdfRendererEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(PdfViewerUiState())
    val uiState: StateFlow<PdfViewerUiState> = _uiState.asStateFlow()

    private var activeSession: PdfDocumentSession? = null
    private var openJob: Job? = null
    private var renderJob: Job? = null
    private var prefetchJob: Job? = null
    private var targetRenderWidthPx: Int = DEFAULT_RENDER_WIDTH_PX
    private var requestedInitialPageNumber: Int = 1

    private var currentLocalFilePath: String? = null

    fun loadDocument(
        documentId: Long,
        renderWidthPx: Int = DEFAULT_RENDER_WIDTH_PX,
        initialPageNumber: Int = 1
    ) {
        targetRenderWidthPx = renderWidthPx.coerceIn(480, PdfPageMath.MAX_BITMAP_SIDE_PX)
        requestedInitialPageNumber = initialPageNumber.coerceAtLeast(1)
        val current = _uiState.value
        if (current.documentId == documentId && activeSession != null && current.error == null) {
            val targetIdx = PdfPageMath.clampPageIndex(requestedInitialPageNumber - 1, current.pageCount)
            if (targetIdx != current.currentPageIndex) {
                goToPageIndex(targetIdx)
            }
            return
        }

        openJob?.cancel()
        renderJob?.cancel()
        prefetchJob?.cancel()
        closeSession()

        _uiState.value = PdfViewerUiState(
            isLoading = true,
            documentId = documentId
        )

        openJob = viewModelScope.launch {
            val doc = runCatching { documentRepository.getDocumentById(documentId) }.getOrNull()
            if (doc == null) {
                _uiState.update {
                    it.copy(isLoading = false, error = PdfViewerError.DocumentNotFound)
                }
                return@launch
            }

            if (!isPdfDocument(doc)) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        documentTitle = doc.title,
                        error = PdfViewerError.NotAPdf
                    )
                }
                return@launch
            }

            _uiState.update { it.copy(documentTitle = doc.title) }
            currentLocalFilePath = doc.localFilePath

            when (val openResult = pdfRendererEngine.open(doc.localFilePath)) {
                is PdfOpenResult.Failure -> {
                    val needsPassword = openResult.error == PdfViewerError.EncryptedOrPasswordProtected
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            showPasswordDialog = needsPassword,
                            passwordError = null,
                            error = openResult.error
                        )
                    }
                }
                is PdfOpenResult.Success -> {
                    activeSession = openResult.session
                    val startIdx = PdfPageMath.clampPageIndex(
                        requestedInitialPageNumber - 1,
                        openResult.session.pageCount
                    )
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            pageCount = openResult.session.pageCount,
                            currentPageIndex = startIdx,
                            error = null
                        )
                    }
                    renderPageInternal(startIdx)
                }
            }
        }
    }

    fun showPasswordPrompt() {
        _uiState.update {
            it.copy(showPasswordDialog = true, passwordError = null)
        }
    }

    fun dismissPasswordPrompt() {
        _uiState.update {
            it.copy(showPasswordDialog = false, isUnlockingPassword = false, passwordError = null)
        }
    }

    fun unlockWithPassword(password: String) {
        val filePath = currentLocalFilePath ?: return
        if (password.isEmpty()) {
            _uiState.update { it.copy(passwordError = "Please enter a password.") }
            return
        }
        val chars = password.toCharArray()
        _uiState.update { it.copy(isUnlockingPassword = true, passwordError = null) }
        openJob?.cancel()
        openJob = viewModelScope.launch {
            try {
                when (val openResult = pdfRendererEngine.openWithPassword(filePath, chars)) {
                    is PdfOpenResult.Failure -> {
                        val stayInDialog = openResult.error == PdfViewerError.IncorrectPassword ||
                            openResult.error == PdfViewerError.EncryptedOrPasswordProtected
                        _uiState.update {
                            it.copy(
                                isUnlockingPassword = false,
                                showPasswordDialog = stayInDialog,
                                passwordError = if (stayInDialog) openResult.error.message else null,
                                error = openResult.error
                            )
                        }
                    }
                    is PdfOpenResult.Success -> {
                        activeSession = openResult.session
                        val startIdx = PdfPageMath.clampPageIndex(
                            requestedInitialPageNumber - 1,
                            openResult.session.pageCount
                        )
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                isUnlockingPassword = false,
                                showPasswordDialog = false,
                                passwordError = null,
                                pageCount = openResult.session.pageCount,
                                currentPageIndex = startIdx,
                                error = null
                            )
                        }
                        renderPageInternal(startIdx)
                    }
                }
            } finally {
                chars.fill('\u0000')
            }
        }
    }

    fun retry() {
        val id = _uiState.value.documentId ?: return
        closeSession()
        loadDocument(id, targetRenderWidthPx, requestedInitialPageNumber)
    }

    fun goToPreviousPage() {
        val current = _uiState.value
        if (!current.canGoPrevious) return
        goToPageIndex(current.currentPageIndex - 1)
    }

    fun goToNextPage() {
        val current = _uiState.value
        if (!current.canGoNext) return
        goToPageIndex(current.currentPageIndex + 1)
    }

    fun goToPageIndex(index: Int) {
        val session = activeSession ?: return
        val clamped = PdfPageMath.clampPageIndex(index, session.pageCount)
        _uiState.update {
            it.copy(
                currentPageIndex = clamped,
                zoomScale = 1f,
                panOffsetX = 0f,
                panOffsetY = 0f,
                error = null
            )
        }
        renderPageInternal(clamped)
    }

    fun openGoToPageDialog() {
        val current = _uiState.value
        if (current.pageCount <= 0) return
        _uiState.update {
            it.copy(
                showGoToPageDialog = true,
                goToPageInput = current.currentPageNumber.toString(),
                goToPageError = null
            )
        }
    }

    fun onGoToPageInputChanged(input: String) {
        _uiState.update { it.copy(goToPageInput = input, goToPageError = null) }
    }

    fun dismissGoToPageDialog() {
        _uiState.update { it.copy(showGoToPageDialog = false, goToPageError = null) }
    }

    fun confirmGoToPage() {
        val current = _uiState.value
        val targetIndex = PdfPageMath.parseOneBasedPageInput(current.goToPageInput, current.pageCount)
        if (targetIndex == null) {
            _uiState.update {
                it.copy(goToPageError = "Enter a page between 1 and ${current.pageCount}")
            }
            return
        }
        _uiState.update { it.copy(showGoToPageDialog = false, goToPageError = null) }
        goToPageIndex(targetIndex)
    }

    fun zoomIn() {
        _uiState.update { state ->
            val next = PdfPageMath.clampZoom(state.zoomScale + 0.5f)
            state.copy(zoomScale = next)
        }
    }

    fun zoomOut() {
        _uiState.update { state ->
            val next = PdfPageMath.clampZoom(state.zoomScale - 0.5f)
            state.copy(
                zoomScale = next,
                panOffsetX = if (next <= 1f) 0f else state.panOffsetX,
                panOffsetY = if (next <= 1f) 0f else state.panOffsetY
            )
        }
    }

    fun resetZoom() {
        _uiState.update {
            it.copy(zoomScale = 1f, panOffsetX = 0f, panOffsetY = 0f)
        }
    }

    fun onTransformGesture(zoomChange: Float, panX: Float, panY: Float, viewportWidth: Float, viewportHeight: Float) {
        _uiState.update { state ->
            val newScale = PdfPageMath.clampZoom(state.zoomScale * zoomChange)
            if (newScale <= 1.01f && state.fitMode == PdfFitMode.FIT_PAGE) {
                state.copy(zoomScale = 1f, panOffsetX = 0f, panOffsetY = 0f)
            } else {
                val maxPanX = ((viewportWidth * (newScale - 1f)) / 2f).coerceAtLeast(0f)
                val maxPanY = ((viewportHeight * (newScale - 1f)) / 2f).coerceAtLeast(0f) +
                    if (state.fitMode == PdfFitMode.FIT_WIDTH) viewportHeight * 0.6f else 0f
                state.copy(
                    zoomScale = newScale,
                    panOffsetX = (state.panOffsetX + panX).coerceIn(-maxPanX, maxPanX),
                    panOffsetY = (state.panOffsetY + panY).coerceIn(-maxPanY, maxPanY)
                )
            }
        }
    }

    fun setFitMode(mode: PdfFitMode) {
        _uiState.update {
            it.copy(
                fitMode = mode,
                zoomScale = 1f,
                panOffsetX = 0f,
                panOffsetY = 0f
            )
        }
    }

    private fun renderPageInternal(pageIndex: Int) {
        val session = activeSession ?: return
        renderJob?.cancel()
        prefetchJob?.cancel()

        _uiState.update { it.copy(isPageRendering = true) }

        renderJob = viewModelScope.launch {
            try {
                when (val result = session.renderPage(pageIndex, targetRenderWidthPx)) {
                    is PdfRenderResult.Success -> {
                        _uiState.update {
                            it.copy(
                                isPageRendering = false,
                                renderedPage = result.page,
                                error = null
                            )
                        }
                        val nextIndex = pageIndex + 1
                        if (nextIndex < session.pageCount) {
                            prefetchJob = viewModelScope.launch {
                                runCatching { session.renderPage(nextIndex, targetRenderWidthPx) }
                            }
                        }
                    }
                    is PdfRenderResult.Failure -> {
                        _uiState.update {
                            it.copy(
                                isPageRendering = false,
                                error = result.error
                            )
                        }
                    }
                }
            } catch (c: CancellationException) {
                throw c
            }
        }
    }

    private fun isPdfDocument(document: Document): Boolean =
        document.fileExtension.equals("pdf", ignoreCase = true) ||
            document.mimeType.equals("application/pdf", ignoreCase = true)

    private fun closeSession() {
        runCatching { activeSession?.close() }
        activeSession = null
    }

    override fun onCleared() {
        openJob?.cancel()
        renderJob?.cancel()
        prefetchJob?.cancel()
        closeSession()
        super.onCleared()
    }

    companion object {
        private const val DEFAULT_RENDER_WIDTH_PX = 1080
    }
}

