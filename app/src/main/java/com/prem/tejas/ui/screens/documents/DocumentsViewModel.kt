package com.prem.tejas.ui.screens.documents

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prem.tejas.data.documents.DocumentExternalLauncher
import com.prem.tejas.data.documents.ExternalOpenResult
import com.prem.tejas.domain.model.Document
import com.prem.tejas.domain.model.DocumentCategory
import com.prem.tejas.domain.model.DocumentImportOutcome
import com.prem.tejas.domain.model.DocumentImportProgress
import com.prem.tejas.domain.model.DocumentSortOption
import com.prem.tejas.domain.repository.DocumentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DocumentsViewModel @Inject constructor(
    private val documentRepository: DocumentRepository,
    private val externalLauncher: DocumentExternalLauncher
) : ViewModel() {

    constructor(documentRepository: DocumentRepository) : this(
        documentRepository = documentRepository,
        externalLauncher = object : DocumentExternalLauncher {
            override fun openDocumentExternally(document: Document): ExternalOpenResult =
                ExternalOpenResult.NoCompatibleViewer(document.fileExtension, document.mimeType)
        }
    )

    private val searchQuery = MutableStateFlow("")
    private val selectedCategory = MutableStateFlow<DocumentCategory?>(null)
    private val sortOption = MutableStateFlow(DocumentSortOption.IMPORTED_DESC)
    private val isImporting = MutableStateFlow(false)
    private val importProgress = MutableStateFlow<DocumentImportProgress?>(null)
    private val selectedDocumentId = MutableStateFlow<Long?>(null)
    private val renameTarget = MutableStateFlow<Document?>(null)
    private val renameInput = MutableStateFlow("")
    private val renameError = MutableStateFlow<String?>(null)
    private val deleteTarget = MutableStateFlow<Document?>(null)
    private val duplicatePrompt = MutableStateFlow<DuplicateImportPrompt?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)

    private val _events = MutableSharedFlow<DocumentsUiEvent>()
    val events: SharedFlow<DocumentsUiEvent> = _events.asSharedFlow()

    init {
        refreshAvailability(showFeedback = false)
    }

    private val documentsFlow = documentRepository.observeDocuments()
        .catch { throwable ->
            errorMessage.value = throwable.message ?: "Unable to load documents."
            emit(emptyList())
        }

    private val controlsFlow = combine(
        searchQuery,
        selectedCategory,
        sortOption,
        isImporting,
        importProgress
    ) { query, category, sort, importing, progress ->
        ControlsBundle(query, category, sort, importing, progress)
    }

    private val dialogsFlow = combine(
        selectedDocumentId,
        renameTarget,
        renameInput,
        renameError,
        deleteTarget
    ) { selectedId, renameDoc, renameText, renameErr, deleteDoc ->
        DialogsBundle(selectedId, renameDoc, renameText, renameErr, deleteDoc)
    }

    private val alertsFlow = combine(
        duplicatePrompt,
        errorMessage
    ) { duplicate, error ->
        AlertsBundle(duplicate, error)
    }

    val uiState: StateFlow<DocumentsUiState> = combine(
        documentsFlow,
        controlsFlow,
        dialogsFlow,
        alertsFlow
    ) { allDocs, controls, dialogs, alerts ->
        val filtered = filterAndSort(
            documents = allDocs,
            query = controls.query,
            category = controls.category,
            sortOption = controls.sort
        )
        val selectedDoc = dialogs.selectedId?.let { id -> allDocs.firstOrNull { it.id == id } }
        DocumentsUiState(
            isLoading = false,
            searchQuery = controls.query,
            selectedCategory = controls.category,
            sortOption = controls.sort,
            documents = filtered,
            totalDocumentCount = allDocs.size,
            missingFileCount = allDocs.count { it.isFileMissing },
            isImporting = controls.importing,
            importProgress = controls.progress,
            selectedDocument = selectedDoc,
            renameTarget = dialogs.renameTarget,
            renameInput = dialogs.renameInput,
            renameError = dialogs.renameError,
            deleteTarget = dialogs.deleteTarget,
            duplicatePrompt = alerts.duplicatePrompt,
            errorMessage = alerts.errorMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DocumentsUiState()
    )

    fun onSearchQueryChanged(query: String) {
        searchQuery.value = query
    }

    fun onCategorySelected(category: DocumentCategory?) {
        selectedCategory.value = if (selectedCategory.value == category) null else category
    }

    fun onSortOptionSelected(option: DocumentSortOption) {
        sortOption.value = option
    }

    fun refreshAvailability(showFeedback: Boolean = true) {
        viewModelScope.launch {
            runCatching {
                documentRepository.verifyFileAvailability()
            }.onSuccess { missingCount ->
                if (showFeedback) {
                    val msg = if (missingCount == 0) {
                        "All documents verified"
                    } else {
                        "$missingCount missing document file(s) detected"
                    }
                    _events.emit(DocumentsUiEvent.ShowMessage(msg))
                }
            }.onFailure { throwable ->
                errorMessage.value = throwable.message ?: "Unable to verify document files."
            }
        }
    }

    fun onImportUrisSelected(uris: List<Uri>) {
        if (uris.isEmpty()) return
        if (isImporting.value) return

        val targetCategory = selectedCategory.value ?: DocumentCategory.OTHER
        isImporting.value = true
        importProgress.value = DocumentImportProgress(
            totalFiles = uris.size,
            completedFiles = 0,
            currentFileName = "",
            bytesCopied = 0L,
            totalBytes = null
        )

        viewModelScope.launch {
            try {
                val outcomes = documentRepository.importDocuments(
                    uris = uris,
                    defaultCategory = targetCategory
                ) { progress ->
                    importProgress.value = progress
                }

                val importedCount = outcomes.count { it is DocumentImportOutcome.Imported }
                val duplicates = outcomes.filterIsInstance<DocumentImportOutcome.Duplicate>()
                val unsupported = outcomes.filterIsInstance<DocumentImportOutcome.UnsupportedFormat>()
                val failed = outcomes.filterIsInstance<DocumentImportOutcome.Failed>()

                if (duplicates.isNotEmpty()) {
                    duplicatePrompt.value = DuplicateImportPrompt(duplicates)
                }

                when {
                    importedCount > 0 && unsupported.isEmpty() && failed.isEmpty() -> {
                        val msg = if (importedCount == 1) {
                            "Document imported"
                        } else {
                            "$importedCount documents imported"
                        }
                        _events.emit(DocumentsUiEvent.ShowMessage(msg))
                    }
                    importedCount > 0 -> {
                        _events.emit(
                            DocumentsUiEvent.ShowMessage(
                                "Imported $importedCount document(s); ${unsupported.size + failed.size} skipped"
                            )
                        )
                    }
                    unsupported.isNotEmpty() -> {
                        val first = unsupported.first()
                        errorMessage.value = "Unsupported format for \"${first.fileName}\"."
                    }
                    failed.isNotEmpty() -> {
                        errorMessage.value = failed.first().reason
                    }
                }
            } catch (t: Throwable) {
                errorMessage.value = t.message ?: "Document import failed."
            } finally {
                isImporting.value = false
                importProgress.value = null
            }
        }
    }

    fun openDocumentById(documentId: Long) {
        selectedDocumentId.value = documentId
    }

    fun openDocumentDetails(document: Document) {
        selectedDocumentId.value = document.id
    }

    fun openExternalDocument(document: Document) {
        when (val result = externalLauncher.openDocumentExternally(document)) {
            ExternalOpenResult.Launched -> Unit
            ExternalOpenResult.MissingFile -> {
                errorMessage.value = "\"${document.title}\" could not be opened because the stored file is missing."
                refreshAvailability(showFeedback = false)
            }
            is ExternalOpenResult.NoCompatibleViewer -> {
                val extLabel = result.extension.uppercase().ifEmpty { "this" }
                errorMessage.value = "No compatible app is installed on this device to open $extLabel files (${result.mimeType}). You can still view file details."
            }
            is ExternalOpenResult.Failed -> {
                errorMessage.value = result.reason
            }
        }
    }

    fun closeDocumentDetails() {
        selectedDocumentId.value = null
    }

    fun requestRename(document: Document) {
        renameTarget.value = document
        renameInput.value = document.title
        renameError.value = null
    }

    fun onRenameInputChanged(value: String) {
        renameInput.value = value
        renameError.value = null
    }

    fun dismissRename() {
        renameTarget.value = null
        renameInput.value = ""
        renameError.value = null
    }

    fun confirmRename() {
        val target = renameTarget.value ?: return
        val trimmed = renameInput.value.trim()
        if (trimmed.isEmpty()) {
            renameError.value = "Document title cannot be empty"
            return
        }
        viewModelScope.launch {
            runCatching {
                documentRepository.renameDocument(target.id, trimmed)
            }.onSuccess {
                dismissRename()
                _events.emit(DocumentsUiEvent.ShowMessage("Document renamed"))
            }.onFailure { throwable ->
                errorMessage.value = throwable.message ?: "Unable to rename document."
            }
        }
    }

    fun onUpdateCategory(document: Document, category: DocumentCategory) {
        if (document.category == category) return
        viewModelScope.launch {
            runCatching {
                documentRepository.updateCategory(document.id, category)
            }.onSuccess {
                _events.emit(DocumentsUiEvent.ShowMessage("Category updated to ${category.label}"))
            }.onFailure { throwable ->
                errorMessage.value = throwable.message ?: "Unable to update category."
            }
        }
    }

    fun requestDelete(document: Document) {
        deleteTarget.value = document
    }

    fun dismissDelete() {
        deleteTarget.value = null
    }

    fun confirmDelete() {
        val target = deleteTarget.value ?: return
        viewModelScope.launch {
            runCatching {
                documentRepository.deleteDocument(target.id)
            }.onSuccess {
                if (selectedDocumentId.value == target.id) {
                    selectedDocumentId.value = null
                }
                deleteTarget.value = null
                _events.emit(DocumentsUiEvent.ShowMessage("Document deleted"))
            }.onFailure { throwable ->
                deleteTarget.value = null
                errorMessage.value = throwable.message ?: "Unable to delete document."
            }
        }
    }

    fun dismissDuplicatePrompt() {
        duplicatePrompt.value = null
    }

    fun dismissError() {
        errorMessage.value = null
    }

    private fun filterAndSort(
        documents: List<Document>,
        query: String,
        category: DocumentCategory?,
        sortOption: DocumentSortOption
    ): List<Document> {
        val trimmedQuery = query.trim()
        val filtered = documents.filter { doc ->
            val matchesCategory = category == null || doc.category == category
            val matchesQuery = trimmedQuery.isEmpty() ||
                doc.title.contains(trimmedQuery, ignoreCase = true) ||
                doc.originalFileName.contains(trimmedQuery, ignoreCase = true) ||
                doc.fileExtension.contains(trimmedQuery, ignoreCase = true)
            matchesCategory && matchesQuery
        }

        val comparator = when (sortOption) {
            DocumentSortOption.IMPORTED_DESC -> compareByDescending<Document> { it.importedAtMillis }
                .thenByDescending { it.id }
            DocumentSortOption.NAME_ASC -> compareBy<Document> { it.title.lowercase() }
                .thenByDescending { it.importedAtMillis }
            DocumentSortOption.SIZE_DESC -> compareByDescending<Document> { it.fileSizeBytes }
                .thenBy { it.title.lowercase() }
        }
        return filtered.sortedWith(comparator)
    }

    private data class ControlsBundle(
        val query: String,
        val category: DocumentCategory?,
        val sort: DocumentSortOption,
        val importing: Boolean,
        val progress: DocumentImportProgress?
    )

    private data class DialogsBundle(
        val selectedId: Long?,
        val renameTarget: Document?,
        val renameInput: String,
        val renameError: String?,
        val deleteTarget: Document?
    )

    private data class AlertsBundle(
        val duplicatePrompt: DuplicateImportPrompt?,
        val errorMessage: String?
    )
}

