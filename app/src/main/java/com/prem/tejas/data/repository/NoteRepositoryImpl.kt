package com.prem.tejas.data.repository

import com.prem.tejas.core.common.IoDispatcher
import com.prem.tejas.data.local.dao.NoteDao
import com.prem.tejas.data.mapper.NoteMapper
import com.prem.tejas.domain.model.Note
import com.prem.tejas.domain.repository.NoteRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject

class NoteRepositoryImpl @Inject constructor(
    private val noteDao: NoteDao,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : NoteRepository {

    override fun observeActiveNotes(): Flow<List<Note>> =
        noteDao.observeActiveNotes().map { list -> list.map(NoteMapper::toDomain) }

    override fun observePinnedNotes(): Flow<List<Note>> =
        noteDao.observePinnedNotes().map { list -> list.map(NoteMapper::toDomain) }

    override fun observeArchivedNotes(): Flow<List<Note>> =
        noteDao.observeArchivedNotes().map { list -> list.map(NoteMapper::toDomain) }

    override fun observeTrashedNotes(): Flow<List<Note>> =
        noteDao.observeTrashedNotes().map { list -> list.map(NoteMapper::toDomain) }

    override fun searchActiveNotes(query: String): Flow<List<Note>> {
        val ftsQuery = NoteMapper.buildFtsQuery(query)
        return if (ftsQuery == null) {
            observeActiveNotes()
        } else {
            noteDao.searchActiveNotesFts(ftsQuery).map { list -> list.map(NoteMapper::toDomain) }
        }
    }

    override suspend fun getNoteById(id: Long): Note? = withContext(ioDispatcher) {
        require(id > 0L) { "Note id must be positive" }
        noteDao.getById(id)?.let(NoteMapper::toDomain)
    }

    override suspend fun insertNote(note: Note): Long = withContext(ioDispatcher) {
        require(note.id >= 0L) { "Note id cannot be negative" }
        require(note.title.isNotBlank() || note.content.isNotBlank()) {
            "Note must have a title or content"
        }
        noteDao.insert(NoteMapper.toEntity(note))
    }

    override suspend fun updateNote(note: Note) = withContext(ioDispatcher) {
        require(note.id > 0L) { "Note id must be positive for update" }
        require(note.title.isNotBlank() || note.content.isNotBlank()) {
            "Note must have a title or content"
        }
        noteDao.update(NoteMapper.toEntity(note))
    }

    override suspend fun setPinned(
        id: Long,
        isPinned: Boolean,
        updatedAtMillis: Long
    ) = withContext(ioDispatcher) {
        require(id > 0L) { "Note id must be positive" }
        noteDao.setPinned(id, isPinned, updatedAtMillis)
    }

    override suspend fun setArchived(
        id: Long,
        isArchived: Boolean,
        updatedAtMillis: Long
    ) = withContext(ioDispatcher) {
        require(id > 0L) { "Note id must be positive" }
        noteDao.setArchived(id, isArchived, updatedAtMillis)
    }

    override suspend fun moveToTrash(
        id: Long,
        trashedAtMillis: Long
    ) = withContext(ioDispatcher) {
        require(id > 0L) { "Note id must be positive" }
        noteDao.moveToTrash(id, trashedAtMillis)
    }

    override suspend fun restoreFromTrash(
        id: Long,
        updatedAtMillis: Long
    ) = withContext(ioDispatcher) {
        require(id > 0L) { "Note id must be positive" }
        noteDao.restoreFromTrash(id, updatedAtMillis)
    }

    override suspend fun deletePermanently(id: Long) = withContext(ioDispatcher) {
        require(id > 0L) { "Note id must be positive" }
        noteDao.deleteById(id)
    }
}

