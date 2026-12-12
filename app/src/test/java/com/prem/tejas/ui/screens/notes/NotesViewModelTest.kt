package com.prem.tejas.ui.screens.notes

import com.prem.tejas.domain.model.Note
import com.prem.tejas.domain.model.NoteCategory
import com.prem.tejas.domain.model.NoteSortOption
import com.prem.tejas.domain.repository.NoteRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NotesViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `create edit pin archive trash restore and delete workflow updates uiState`() = runTest {
        val repository = FakeNoteRepository()
        val viewModel = NotesViewModel(repository)
        val collector = backgroundScope.launch(testDispatcher) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        // Create note
        viewModel.openCreateNote()
        viewModel.onEditorTitleChanged("Sprint Retro")
        viewModel.onEditorContentChanged("Review Room FTS4 performance")
        viewModel.onEditorCategoryChanged(NoteCategory.WORK)
        viewModel.onEditorTagsChanged("sprint, room")
        viewModel.onEditorPinToggled()
        viewModel.saveNote()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.editorState)
        assertEquals(1, viewModel.uiState.value.pinnedNotes.size)
        val created = viewModel.uiState.value.pinnedNotes.first()
        assertEquals("Sprint Retro", created.title)
        assertEquals(NoteCategory.WORK, created.category)
        assertEquals(listOf("sprint", "room"), created.tags)
        assertTrue(created.isPinned)

        // Edit note
        viewModel.openEditNote(created)
        viewModel.onEditorTitleChanged("Sprint Retro v2")
        viewModel.saveNote()
        advanceUntilIdle()

        assertEquals("Sprint Retro v2", viewModel.uiState.value.pinnedNotes.first().title)

        // Unpin -> moves to otherNotes
        viewModel.onTogglePin(viewModel.uiState.value.pinnedNotes.first())
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.pinnedNotes.isEmpty())
        assertEquals(1, viewModel.uiState.value.otherNotes.size)

        // Archive and restore
        val unpinned = viewModel.uiState.value.otherNotes.first()
        viewModel.onArchiveNote(unpinned)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.otherNotes.isEmpty())
        assertEquals(1, viewModel.uiState.value.archivedNotes.size)

        viewModel.onRestoreFromArchive(viewModel.uiState.value.archivedNotes.first())
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.otherNotes.size)
        assertTrue(viewModel.uiState.value.archivedNotes.isEmpty())

        // Trash, restore, trash again, permanent delete
        viewModel.onMoveToTrash(viewModel.uiState.value.otherNotes.first())
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.trashedNotes.size)

        viewModel.onRestoreFromTrash(viewModel.uiState.value.trashedNotes.first())
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.otherNotes.size)

        viewModel.onMoveToTrash(viewModel.uiState.value.otherNotes.first())
        advanceUntilIdle()
        val trashed = viewModel.uiState.value.trashedNotes.first()
        viewModel.requestPermanentDelete(trashed)
        assertNotNull(viewModel.uiState.value.notePendingPermanentDelete)

        viewModel.confirmPermanentDelete()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.notePendingPermanentDelete)
        assertTrue(viewModel.uiState.value.trashedNotes.isEmpty())

        collector.cancel()
    }

    @Test
    fun `search category filter and sort options filter active notes accurately`() = runTest {
        val repository = FakeNoteRepository(
            initialNotes = listOf(
                Note(
                    id = 1L,
                    title = "Zebra Idea",
                    content = "Build offline search",
                    category = NoteCategory.IDEAS,
                    tags = listOf("search"),
                    createdAtMillis = 100L,
                    updatedAtMillis = 300L
                ),
                Note(
                    id = 2L,
                    title = "Alpha Study",
                    content = "Read SQLite FTS4 docs",
                    category = NoteCategory.STUDY,
                    tags = listOf("sqlite"),
                    createdAtMillis = 200L,
                    updatedAtMillis = 100L
                )
            )
        )
        val viewModel = NotesViewModel(repository)
        val collector = backgroundScope.launch(testDispatcher) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        // Default UPDATED_DESC
        assertEquals(listOf("Zebra Idea", "Alpha Study"), viewModel.uiState.value.otherNotes.map { it.title })

        // TITLE_ASC
        viewModel.onSortOptionSelected(NoteSortOption.TITLE_ASC)
        advanceUntilIdle()
        assertEquals(listOf("Alpha Study", "Zebra Idea"), viewModel.uiState.value.otherNotes.map { it.title })

        // Category filter
        viewModel.onCategorySelected(NoteCategory.IDEAS)
        advanceUntilIdle()
        assertEquals(listOf("Zebra Idea"), viewModel.uiState.value.otherNotes.map { it.title })

        // Clear category and search
        viewModel.onCategorySelected(null)
        viewModel.onSearchQueryChanged("FTS4")
        advanceUntilIdle()
        assertEquals(listOf("Alpha Study"), viewModel.uiState.value.otherNotes.map { it.title })

        collector.cancel()
    }

    @Test
    fun `empty editor validation prevents save and unsaved changes prompt discard dialog`() = runTest {
        val repository = FakeNoteRepository()
        val viewModel = NotesViewModel(repository)
        val collector = backgroundScope.launch(testDispatcher) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.openCreateNote()
        viewModel.saveNote()
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.editorState?.validationError)

        viewModel.onEditorTitleChanged("Draft")
        viewModel.requestDismissEditor()
        assertTrue(viewModel.uiState.value.showDiscardChangesDialog)

        viewModel.confirmDiscardChanges()
        assertFalse(viewModel.uiState.value.showDiscardChangesDialog)
        assertNull(viewModel.uiState.value.editorState)

        collector.cancel()
    }

    @Test
    fun `repository failure surfaces errorMessage without crashing`() = runTest {
        val repository = FakeNoteRepository().apply { failOnInsert = true }
        val viewModel = NotesViewModel(repository)
        val collector = backgroundScope.launch(testDispatcher) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        viewModel.openCreateNote()
        viewModel.onEditorTitleChanged("Will fail")
        viewModel.saveNote()
        advanceUntilIdle()

        assertEquals("Insert failed", viewModel.uiState.value.errorMessage)
        assertFalse(viewModel.uiState.value.editorState?.isSaving == true)

        viewModel.dismissError()
        assertNull(viewModel.uiState.value.errorMessage)
        collector.cancel()
    }

    @Test
    fun `full page editor supports long notes and save continue discard actions`() = runTest {
        val repository = FakeNoteRepository()
        val viewModel = NotesViewModel(repository)
        val collector = backgroundScope.launch(testDispatcher) {
            viewModel.uiState.collect()
        }
        advanceUntilIdle()

        val longBody = (1..120).joinToString("\n") { "Paragraph $it: Offline personal intelligence architecture note line." }

        // Create long note with category & tags
        viewModel.openCreateNote()
        viewModel.onEditorTitleChanged("Long Architecture Specification")
        viewModel.onEditorContentChanged(longBody)
        viewModel.onEditorCategoryChanged(NoteCategory.STUDY)
        viewModel.onEditorTagsChanged("architecture, longform, offline")
        viewModel.requestDismissEditor()
        assertTrue(viewModel.uiState.value.showDiscardChangesDialog)

        // Continue Editing keeps editor and unsaved text intact
        viewModel.dismissDiscardDialog()
        assertFalse(viewModel.uiState.value.showDiscardChangesDialog)
        assertNotNull(viewModel.uiState.value.editorState)
        assertEquals(longBody, viewModel.uiState.value.editorState?.content)

        // Save Changes from unsaved-changes dialog persists the note and closes editor
        viewModel.requestDismissEditor()
        assertTrue(viewModel.uiState.value.showDiscardChangesDialog)
        viewModel.saveChangesFromDialog()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.showDiscardChangesDialog)
        assertNull(viewModel.uiState.value.editorState)
        assertEquals(1, viewModel.uiState.value.otherNotes.size)
        val saved = viewModel.uiState.value.otherNotes.first()
        assertEquals("Long Architecture Specification", saved.title)
        assertEquals(longBody, saved.content)
        assertEquals(NoteCategory.STUDY, saved.category)
        assertEquals(listOf("architecture", "longform", "offline"), saved.tags)

        // Reopen without edits -> Back closes immediately without dialog
        viewModel.openEditNote(saved)
        viewModel.requestDismissEditor()
        assertFalse(viewModel.uiState.value.showDiscardChangesDialog)
        assertNull(viewModel.uiState.value.editorState)

        collector.cancel()
    }

    private class FakeNoteRepository(
        initialNotes: List<Note> = emptyList()
    ) : NoteRepository {
        private val notesFlow = MutableStateFlow(initialNotes)
        private var nextId = (initialNotes.maxOfOrNull { it.id } ?: 0L) + 1L
        var failOnInsert = false

        override fun observeActiveNotes(): Flow<List<Note>> =
            notesFlow.map { list -> list.filter { !it.isArchived && !it.isTrashed } }

        override fun observePinnedNotes(): Flow<List<Note>> =
            notesFlow.map { list -> list.filter { it.isPinned && !it.isArchived && !it.isTrashed } }

        override fun observeArchivedNotes(): Flow<List<Note>> =
            notesFlow.map { list -> list.filter { it.isArchived && !it.isTrashed } }

        override fun observeTrashedNotes(): Flow<List<Note>> =
            notesFlow.map { list -> list.filter { it.isTrashed } }

        override fun searchActiveNotes(query: String): Flow<List<Note>> {
            val trimmed = query.trim().lowercase()
            if (trimmed.isEmpty()) return observeActiveNotes()
            return observeActiveNotes().map { list ->
                list.filter { note ->
                    note.title.lowercase().contains(trimmed) ||
                        note.content.lowercase().contains(trimmed) ||
                        note.tags.any { it.lowercase().contains(trimmed) }
                }
            }
        }

        override suspend fun getNoteById(id: Long): Note? =
            notesFlow.value.firstOrNull { it.id == id }

        override suspend fun insertNote(note: Note): Long {
            if (failOnInsert) throw IllegalStateException("Insert failed")
            val id = nextId++
            notesFlow.value = notesFlow.value + note.copy(id = id)
            return id
        }

        override suspend fun updateNote(note: Note) {
            notesFlow.value = notesFlow.value.map { if (it.id == note.id) note else it }
        }

        override suspend fun setPinned(id: Long, isPinned: Boolean, updatedAtMillis: Long) {
            notesFlow.value = notesFlow.value.map {
                if (it.id == id) it.copy(isPinned = isPinned, updatedAtMillis = updatedAtMillis) else it
            }
        }

        override suspend fun setArchived(id: Long, isArchived: Boolean, updatedAtMillis: Long) {
            notesFlow.value = notesFlow.value.map {
                if (it.id == id) it.copy(isArchived = isArchived, isPinned = false, updatedAtMillis = updatedAtMillis) else it
            }
        }

        override suspend fun moveToTrash(id: Long, trashedAtMillis: Long) {
            notesFlow.value = notesFlow.value.map {
                if (it.id == id) it.copy(isTrashed = true, isPinned = false, trashedAtMillis = trashedAtMillis) else it
            }
        }

        override suspend fun restoreFromTrash(id: Long, updatedAtMillis: Long) {
            notesFlow.value = notesFlow.value.map {
                if (it.id == id) it.copy(isTrashed = false, isArchived = false, trashedAtMillis = null, updatedAtMillis = updatedAtMillis) else it
            }
        }

        override suspend fun deletePermanently(id: Long) {
            notesFlow.value = notesFlow.value.filterNot { it.id == id }
        }
    }
}

