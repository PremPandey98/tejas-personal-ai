package com.prem.tejas.ui.screens.documents

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prem.tejas.data.documents.TextDocumentReader
import com.prem.tejas.data.documents.TextPreviewError
import com.prem.tejas.data.documents.TextPreviewReadResult
import com.prem.tejas.domain.repository.DocumentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DocumentPreviewViewModel @Inject constructor(
    private val documentRepository: DocumentRepository,
    private val textReader: TextDocumentReader
) : ViewModel() {

    private val _uiState = MutableStateFlow(DocumentPreviewUiState())
    val uiState: StateFlow<DocumentPreviewUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    fun loadDocument(documentId: Long, forceReload: Boolean = false) {
        val current = _uiState.value
        if (!forceReload && current.documentId == documentId && !current.isLoading && current.error == null) {
            return
        }

        loadJob?.cancel()
        _uiState.value = DocumentPreviewUiState(
            isLoading = true,
            documentId = documentId
        )

        loadJob = viewModelScope.launch {
            val doc = runCatching { documentRepository.getDocumentById(documentId) }.getOrNull()
            if (doc == null) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = TextPreviewError.ReadFailed("Document record was not found.")
                    )
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    documentTitle = doc.title,
                    fileExtension = doc.fileExtension.uppercase()
                )
            }

            when (
                val result = textReader.readPreview(
                    localFilePath = doc.localFilePath,
                    fileExtension = doc.fileExtension,
                    mimeType = doc.mimeType
                )
            ) {
                is TextPreviewReadResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            formatKind = result.formatKind,
                            rawText = result.rawText,
                            csvRows = result.csvRows,
                            totalBytes = result.totalBytes,
                            previewBytes = result.previewBytes,
                            isTruncated = result.isTruncated,
                            encodingLabel = result.encodingLabel,
                            error = null
                        )
                    }
                }
                is TextPreviewReadResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = result.error
                        )
                    }
                }
            }
        }
    }

    fun toggleCsvMode() {
        _uiState.update { it.copy(showCsvAsTable = !it.showCsvAsTable) }
    }

    fun retry() {
        val id = _uiState.value.documentId ?: return
        loadDocument(id, forceReload = true)
    }
}

