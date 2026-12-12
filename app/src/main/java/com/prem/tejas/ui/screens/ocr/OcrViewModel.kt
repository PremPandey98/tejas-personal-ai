package com.prem.tejas.ui.screens.ocr

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prem.tejas.domain.model.Document
import com.prem.tejas.domain.model.OcrPageResult
import com.prem.tejas.domain.repository.DocumentRepository
import com.prem.tejas.domain.repository.OcrRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class OcrViewModel @Inject constructor(
    private val documentRepository: DocumentRepository,
    private val ocrRepository: OcrRepository
) : ViewModel() {

    private val selectedDocumentId = MutableStateFlow<Long?>(null)
    private val showPasswordDialog = MutableStateFlow(false)
    private val passwordError = MutableStateFlow<String?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)

    private val _events = MutableSharedFlow<OcrUiEvent>()
    val events: SharedFlow<OcrUiEvent> = _events.asSharedFlow()

    private val selectedStatusFlow = selectedDocumentId.flatMapLatest { id ->
        if (id == null) flowOf(null) else ocrRepository.observeOcrStatus(id)
    }

    private val selectedPagesFlow = selectedDocumentId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else ocrRepository.observeOcrPages(id)
    }

    private val selectedDetailFlow = combine(
        selectedDocumentId,
        selectedStatusFlow,
        selectedPagesFlow
    ) { docId, status, pages ->
        Triple(docId, status, pages)
    }

    private val dialogStateFlow = combine(showPasswordDialog, passwordError, errorMessage) { show, pErr, err ->
        Triple(show, pErr, err)
    }

    val uiState: StateFlow<OcrUiState> = combine(
        documentRepository.observeDocuments(),
        ocrRepository.observeAllOcrStatuses(),
        selectedDetailFlow,
        dialogStateFlow
    ) { allDocs, allStatuses, detail, dialogState ->
        val (docId, status, pages) = detail
        val (showPwd, pwdErr, error) = dialogState
        val pdfDocs = allDocs.filter(::isPdf)
        val statusByDocId = allStatuses.associateBy { it.documentId }
        val overviewItems = pdfDocs.map { doc ->
            PdfOcrOverviewItem(
                document = doc,
                summary = statusByDocId[doc.id]
            )
        }
        val selectedDoc = docId?.let { id -> allDocs.firstOrNull { it.id == id } }
        OcrUiState(
            isLoading = false,
            selectedDocumentId = docId,
            document = selectedDoc,
            summary = status ?: docId?.let { statusByDocId[it] },
            pages = pages,
            pdfOverviewItems = overviewItems,
            showPasswordDialog = showPwd,
            passwordError = pwdErr,
            errorMessage = error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = OcrUiState()
    )

    fun setDocumentId(documentId: Long?) {
        selectedDocumentId.value = documentId
    }

    fun startOcr(documentId: Long? = selectedDocumentId.value) {
        val targetId = documentId ?: return
        viewModelScope.launch {
            val started = runCatching { ocrRepository.startOcr(targetId) }
                .onFailure { throwable ->
                    errorMessage.value = throwable.message ?: "Unable to start OCR."
                }
                .getOrDefault(false)
            if (started) {
                _events.emit(OcrUiEvent.ShowMessage("OCR started"))
            }
        }
    }

    fun cancelOcr(documentId: Long? = selectedDocumentId.value) {
        val targetId = documentId ?: return
        viewModelScope.launch {
            runCatching { ocrRepository.cancelOcr(targetId) }
                .onSuccess { _events.emit(OcrUiEvent.ShowMessage("OCR cancelled")) }
                .onFailure { throwable ->
                    errorMessage.value = throwable.message ?: "Unable to cancel OCR."
                }
        }
    }

    fun retryOcr(documentId: Long? = selectedDocumentId.value) {
        val targetId = documentId ?: return
        viewModelScope.launch {
            val started = runCatching { ocrRepository.retryOcr(targetId) }
                .onFailure { throwable ->
                    errorMessage.value = throwable.message ?: "Unable to retry OCR."
                }
                .getOrDefault(false)
            if (started) {
                _events.emit(OcrUiEvent.ShowMessage("Retrying OCR"))
            }
        }
    }

    fun buildCombinedText(pages: List<OcrPageResult>): String =
        pages.filter { it.recognizedText.isNotBlank() }
            .joinToString("\n\n") { page ->
                "--- Page ${page.pageNumber} ---\n${page.recognizedText}"
            }

    fun openPasswordDialog() {
        passwordError.value = null
        showPasswordDialog.value = true
    }

    fun dismissPasswordDialog() {
        showPasswordDialog.value = false
        passwordError.value = null
    }

    fun unlockAndRunOcr(documentId: Long? = selectedDocumentId.value, password: String) {
        val targetId = documentId ?: return
        if (password.isEmpty()) {
            passwordError.value = "Please enter a password."
            return
        }
        val chars = password.toCharArray()
        showPasswordDialog.value = false
        passwordError.value = null
        viewModelScope.launch {
            try {
                val started = runCatching { ocrRepository.startOcrWithPassword(targetId, chars) }
                    .onFailure { throwable ->
                        errorMessage.value = throwable.message ?: "Unable to unlock PDF for OCR."
                    }
                    .getOrDefault(false)
                if (started) {
                    _events.emit(OcrUiEvent.ShowMessage("Unlocking PDF and running OCR"))
                }
            } finally {
                chars.fill('\u0000')
            }
        }
    }

    fun dismissError() {
        errorMessage.value = null
    }

    private fun isPdf(doc: Document): Boolean =
        doc.fileExtension.equals("pdf", ignoreCase = true) ||
            doc.mimeType.equals("application/pdf", ignoreCase = true)
}

