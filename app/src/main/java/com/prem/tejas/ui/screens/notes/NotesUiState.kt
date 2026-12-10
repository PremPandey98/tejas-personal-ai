package com.prem.tejas.ui.screens.notes

import androidx.compose.runtime.Immutable
import com.prem.tejas.domain.model.Note
import com.prem.tejas.domain.model.NoteCategory
import com.prem.tejas.domain.model.NoteSortOption

enum class NotesViewSection(val label: String) {
    ACTIVE("Notes"),
    ARCHIVED("Archived"),
    TRASH("Trash")
}

@Immutable
data class NoteEditorState(
    val editingNoteId: Long? = null,
    val title: String = "",
    val content: String = "",
    val category: NoteCategory = NoteCategory.PERSONAL,
    val tagsInput: String = "",
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val isTrashed: Boolean = false,
    val trashedAtMillis: Long? = null,
    val createdAtMillis: Long? = null,
    val updatedAtMillis: Long? = null,
    val initialTitle: String = "",
    val initialContent: String = "",
    val initialCategory: NoteCategory = NoteCategory.PERSONAL,
    val initialTagsInput: String = "",
    val initialIsPinned: Boolean = false,
    val validationError: String? = null,
    val isSaving: Boolean = false
) {
    val isEditing: Boolean get() = editingNoteId != null
    val hasUnsavedChanges: Boolean
        get() = title != initialTitle ||
            content != initialContent ||
            category != initialCategory ||
            tagsInput != initialTagsInput ||
            isPinned != initialIsPinned
}

@Immutable
data class NotesUiState(
    val isLoading: Boolean = true,
    val selectedSection: NotesViewSection = NotesViewSection.ACTIVE,
    val searchQuery: String = "",
    val selectedCategory: NoteCategory? = null,
    val sortOption: NoteSortOption = NoteSortOption.UPDATED_DESC,
    val pinnedNotes: List<Note> = emptyList(),
    val otherNotes: List<Note> = emptyList(),
    val archivedNotes: List<Note> = emptyList(),
    val trashedNotes: List<Note> = emptyList(),
    val editorState: NoteEditorState? = null,
    val notePendingPermanentDelete: Note? = null,
    val showDiscardChangesDialog: Boolean = false,
    val errorMessage: String? = null
)

sealed interface NotesUiEvent {
    data class ShowMessage(val message: String) : NotesUiEvent
}

