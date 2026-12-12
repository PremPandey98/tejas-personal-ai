package com.prem.tejas.ui.screens.documents

import androidx.compose.runtime.Immutable
import com.prem.tejas.domain.model.Document
import com.prem.tejas.domain.model.DocumentCategory
import com.prem.tejas.domain.model.DocumentImportOutcome
import com.prem.tejas.domain.model.DocumentImportProgress
import com.prem.tejas.domain.model.DocumentSortOption

@Immutable
data class DuplicateImportPrompt(
    val duplicates: List<DocumentImportOutcome.Duplicate>
)

@Immutable
data class DocumentsUiState(
    val isLoading: Boolean = true,
    val searchQuery: String = "",
    val selectedCategory: DocumentCategory? = null,
    val sortOption: DocumentSortOption = DocumentSortOption.IMPORTED_DESC,
    val documents: List<Document> = emptyList(),
    val totalDocumentCount: Int = 0,
    val missingFileCount: Int = 0,
    val isImporting: Boolean = false,
    val importProgress: DocumentImportProgress? = null,
    val selectedDocument: Document? = null,
    val renameTarget: Document? = null,
    val renameInput: String = "",
    val renameError: String? = null,
    val deleteTarget: Document? = null,
    val duplicatePrompt: DuplicateImportPrompt? = null,
    val errorMessage: String? = null
)

sealed interface DocumentsUiEvent {
    data class ShowMessage(val message: String) : DocumentsUiEvent
}

