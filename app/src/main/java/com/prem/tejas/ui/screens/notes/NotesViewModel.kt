package com.prem.tejas.ui.screens.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prem.tejas.data.mapper.NoteMapper
import com.prem.tejas.domain.model.Note
import com.prem.tejas.domain.model.NoteCategory
import com.prem.tejas.domain.model.NoteSortOption
import com.prem.tejas.domain.repository.NoteRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class NotesViewModel @Inject constructor(
    private val noteRepository: NoteRepository
) : ViewModel() {

    private val selectedSection = MutableStateFlow(NotesViewSection.ACTIVE)
    private val searchQuery = MutableStateFlow("")
    private val selectedCategory = MutableStateFlow<NoteCategory?>(null)
    private val sortOption = MutableStateFlow(NoteSortOption.UPDATED_DESC)
    private val editorState = MutableStateFlow<NoteEditorState?>(null)
    private val notePendingPermanentDelete = MutableStateFlow<Note?>(null)
    private val showDiscardChangesDialog = MutableStateFlow(false)
    private val errorMessage = MutableStateFlow<String?>(null)

    private val _events = MutableSharedFlow<NotesUiEvent>()
    val events: SharedFlow<NotesUiEvent> = _events.asSharedFlow()

    private val activeNotesFlow = searchQuery
        .flatMapLatest { query ->
            noteRepository.searchActiveNotes(query)
        }
        .catch { throwable ->
            errorMessage.value = throwable.message ?: "Unable to load notes."
            emit(emptyList())
        }

    private val archivedNotesFlow = noteRepository.observeArchivedNotes()
        .catch { throwable ->
            errorMessage.value = throwable.message ?: "Unable to load archived notes."
            emit(emptyList())
        }

    private val trashedNotesFlow = noteRepository.observeTrashedNotes()
        .catch { throwable ->
            errorMessage.value = throwable.message ?: "Unable to load trash."
            emit(emptyList())
        }

    private val dataFlow = combine(
        activeNotesFlow,
        archivedNotesFlow,
        trashedNotesFlow
    ) { active, archived, trashed ->
        NotesDataBundle(active, archived, trashed)
    }

    private val filterControlsFlow = combine(
        selectedSection,
        searchQuery,
        selectedCategory,
        sortOption
    ) { section, query, category, sort ->
        NotesFilterBundle(section, query, category, sort)
    }

    private val sheetControlsFlow = combine(
        editorState,
        notePendingPermanentDelete,
        showDiscardChangesDialog,
        errorMessage
    ) { editor, deleteTarget, discardDialog, error ->
        NotesSheetBundle(editor, deleteTarget, discardDialog, error)
    }

    val uiState: StateFlow<NotesUiState> = combine(
        dataFlow,
        filterControlsFlow,
        sheetControlsFlow
    ) { data, filters, sheets ->
        val filteredActive = filterAndSort(
            notes = data.active,
            category = filters.category,
            sortOption = filters.sortOption,
            query = null // already FTS-filtered (and we also allow tag match below if needed)
        )
        val pinned = filteredActive.filter { it.isPinned }
        val others = filteredActive.filterNot { it.isPinned }

        val filteredArchived = filterAndSort(
            notes = data.archived,
            category = filters.category,
            sortOption = filters.sortOption,
            query = filters.query
        )
        val filteredTrashed = filterAndSort(
            notes = data.trashed,
            category = filters.category,
            sortOption = filters.sortOption,
            query = filters.query
        )

        NotesUiState(
            isLoading = false,
            selectedSection = filters.section,
            searchQuery = filters.query,
            selectedCategory = filters.category,
            sortOption = filters.sortOption,
            pinnedNotes = pinned,
            otherNotes = others,
            archivedNotes = filteredArchived,
            trashedNotes = filteredTrashed,
            editorState = sheets.editor,
            notePendingPermanentDelete = sheets.deleteTarget,
            showDiscardChangesDialog = sheets.discardDialog,
            errorMessage = sheets.error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = NotesUiState(isLoading = true)
    )

    fun onSectionSelected(section: NotesViewSection) {
        selectedSection.value = section
    }

    fun onSearchQueryChanged(query: String) {
        searchQuery.value = query
    }

    fun onCategorySelected(category: NoteCategory?) {
        selectedCategory.value = if (selectedCategory.value == category) null else category
    }

    fun onSortOptionSelected(option: NoteSortOption) {
        sortOption.value = option
    }

    fun openNoteById(noteId: Long) {
        viewModelScope.launch {
            val note = noteRepository.getNoteById(noteId)
            if (note != null) {
                openEditNote(note)
            } else {
                errorMessage.value = "Note not found."
            }
        }
    }

    fun openCreateNote() {
        editorState.value = NoteEditorState(
            category = selectedCategory.value ?: NoteCategory.PERSONAL,
            initialCategory = selectedCategory.value ?: NoteCategory.PERSONAL
        )
    }

    fun openEditNote(note: Note) {
        val tagsText = note.tags.joinToString(", ")
        editorState.value = NoteEditorState(
            editingNoteId = note.id,
            title = note.title,
            content = note.content,
            category = note.category,
            tagsInput = tagsText,
            isPinned = note.isPinned,
            isArchived = note.isArchived,
            isTrashed = note.isTrashed,
            trashedAtMillis = note.trashedAtMillis,
            createdAtMillis = note.createdAtMillis,
            updatedAtMillis = note.updatedAtMillis,
            initialTitle = note.title,
            initialContent = note.content,
            initialCategory = note.category,
            initialTagsInput = tagsText,
            initialIsPinned = note.isPinned
        )
    }

    fun onEditorTitleChanged(value: String) {
        editorState.update { it?.copy(title = value, validationError = null) }
    }

    fun onEditorContentChanged(value: String) {
        editorState.update { it?.copy(content = value, validationError = null) }
    }

    fun onEditorCategoryChanged(category: NoteCategory) {
        editorState.update { it?.copy(category = category) }
    }

    fun onEditorTagsChanged(tagsInput: String) {
        editorState.update { it?.copy(tagsInput = tagsInput) }
    }

    fun onEditorPinToggled() {
        editorState.update { it?.copy(isPinned = !it.isPinned) }
    }

    fun requestDismissEditor() {
        val current = editorState.value ?: return
        if (current.isSaving) return
        if (current.hasUnsavedChanges) {
            showDiscardChangesDialog.value = true
        } else {
            editorState.value = null
        }
    }

    fun dismissDiscardDialog() {
        showDiscardChangesDialog.value = false
    }

    fun confirmDiscardChanges() {
        showDiscardChangesDialog.value = false
        editorState.value = null
    }

    fun saveChangesFromDialog() {
        showDiscardChangesDialog.value = false
        saveNote()
    }

    fun saveNote() {
        val current = editorState.value ?: return
        if (current.isSaving) return

        val trimmedTitle = current.title.trim()
        val trimmedContent = current.content.trim()
        if (trimmedTitle.isEmpty() && trimmedContent.isEmpty()) {
            editorState.value = current.copy(
                validationError = "Please enter a title or note content"
            )
            return
        }

        val resolvedTitle = trimmedTitle.ifEmpty { "Untitled note" }
        val resolvedTags = NoteMapper.parseTagsInput(current.tagsInput)

        editorState.value = current.copy(isSaving = true, validationError = null)
        viewModelScope.launch {
            runCatching {
                val now = System.currentTimeMillis()
                val note = Note(
                    id = current.editingNoteId ?: 0L,
                    title = resolvedTitle,
                    content = current.content.trimEnd(),
                    category = current.category,
                    tags = resolvedTags,
                    isPinned = if (current.isArchived || current.isTrashed) false else current.isPinned,
                    isArchived = current.isArchived,
                    isTrashed = current.isTrashed,
                    trashedAtMillis = current.trashedAtMillis,
                    createdAtMillis = current.createdAtMillis ?: now,
                    updatedAtMillis = now
                )
                if (current.isEditing) {
                    noteRepository.updateNote(note)
                } else {
                    noteRepository.insertNote(note)
                }
            }.onSuccess {
                editorState.value = null
                showDiscardChangesDialog.value = false
                _events.emit(
                    NotesUiEvent.ShowMessage(
                        if (current.isEditing) "Note updated" else "Note saved"
                    )
                )
            }.onFailure { throwable ->
                editorState.update { it?.copy(isSaving = false) }
                errorMessage.value = throwable.message ?: "Unable to save note."
            }
        }
    }

    fun onTogglePin(note: Note) {
        viewModelScope.launch {
            runCatching {
                noteRepository.setPinned(note.id, !note.isPinned)
            }.onFailure { throwable ->
                errorMessage.value = throwable.message ?: "Unable to update pin status."
            }
        }
    }

    fun onArchiveNote(note: Note) {
        viewModelScope.launch {
            runCatching {
                noteRepository.setArchived(note.id, true)
            }.onSuccess {
                _events.emit(NotesUiEvent.ShowMessage("Note archived"))
            }.onFailure { throwable ->
                errorMessage.value = throwable.message ?: "Unable to archive note."
            }
        }
    }

    fun onRestoreFromArchive(note: Note) {
        viewModelScope.launch {
            runCatching {
                noteRepository.setArchived(note.id, false)
            }.onSuccess {
                _events.emit(NotesUiEvent.ShowMessage("Note restored"))
            }.onFailure { throwable ->
                errorMessage.value = throwable.message ?: "Unable to restore note."
            }
        }
    }

    fun onMoveToTrash(note: Note) {
        viewModelScope.launch {
            runCatching {
                noteRepository.moveToTrash(note.id)
            }.onSuccess {
                _events.emit(NotesUiEvent.ShowMessage("Moved to trash"))
            }.onFailure { throwable ->
                errorMessage.value = throwable.message ?: "Unable to move note to trash."
            }
        }
    }

    fun onRestoreFromTrash(note: Note) {
        viewModelScope.launch {
            runCatching {
                noteRepository.restoreFromTrash(note.id)
            }.onSuccess {
                _events.emit(NotesUiEvent.ShowMessage("Note restored from trash"))
            }.onFailure { throwable ->
                errorMessage.value = throwable.message ?: "Unable to restore note."
            }
        }
    }

    fun requestPermanentDelete(note: Note) {
        notePendingPermanentDelete.value = note
    }

    fun dismissPermanentDelete() {
        notePendingPermanentDelete.value = null
    }

    fun confirmPermanentDelete() {
        val target = notePendingPermanentDelete.value ?: return
        viewModelScope.launch {
            runCatching {
                noteRepository.deletePermanently(target.id)
            }.onSuccess {
                notePendingPermanentDelete.value = null
                _events.emit(NotesUiEvent.ShowMessage("Note permanently deleted"))
            }.onFailure { throwable ->
                notePendingPermanentDelete.value = null
                errorMessage.value = throwable.message ?: "Unable to delete note."
            }
        }
    }

    fun dismissError() {
        errorMessage.value = null
    }

    private fun filterAndSort(
        notes: List<Note>,
        category: NoteCategory?,
        sortOption: NoteSortOption,
        query: String?
    ): List<Note> {
        val trimmedQuery = query?.trim().orEmpty()
        val filtered = notes.filter { note ->
            val matchesCategory = category == null || note.category == category
            val matchesQuery = trimmedQuery.isEmpty() ||
                note.title.contains(trimmedQuery, ignoreCase = true) ||
                note.content.contains(trimmedQuery, ignoreCase = true) ||
                note.tags.any { it.contains(trimmedQuery, ignoreCase = true) }
            matchesCategory && matchesQuery
        }

        val comparator = when (sortOption) {
            NoteSortOption.UPDATED_DESC -> compareByDescending<Note> { it.updatedAtMillis }
                .thenByDescending { it.id }
            NoteSortOption.CREATED_DESC -> compareByDescending<Note> { it.createdAtMillis }
                .thenByDescending { it.id }
            NoteSortOption.TITLE_ASC -> compareBy<Note> { it.title.lowercase() }
                .thenByDescending { it.updatedAtMillis }
                .thenByDescending { it.id }
        }
        return filtered.sortedWith(comparator)
    }

    private data class NotesDataBundle(
        val active: List<Note>,
        val archived: List<Note>,
        val trashed: List<Note>
    )

    private data class NotesFilterBundle(
        val section: NotesViewSection,
        val query: String,
        val category: NoteCategory?,
        val sortOption: NoteSortOption
    )

    private data class NotesSheetBundle(
        val editor: NoteEditorState?,
        val deleteTarget: Note?,
        val discardDialog: Boolean,
        val error: String?
    )
}

