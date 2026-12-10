package com.prem.tejas.domain.repository

import com.prem.tejas.domain.model.Note
import kotlinx.coroutines.flow.Flow

interface NoteRepository {
    fun observeActiveNotes(): Flow<List<Note>>
    fun observePinnedNotes(): Flow<List<Note>>
    fun observeArchivedNotes(): Flow<List<Note>>
    fun observeTrashedNotes(): Flow<List<Note>>
    fun searchActiveNotes(query: String): Flow<List<Note>>

    suspend fun getNoteById(id: Long): Note?
    suspend fun insertNote(note: Note): Long
    suspend fun updateNote(note: Note)
    suspend fun setPinned(id: Long, isPinned: Boolean, updatedAtMillis: Long = System.currentTimeMillis())
    suspend fun setArchived(id: Long, isArchived: Boolean, updatedAtMillis: Long = System.currentTimeMillis())
    suspend fun moveToTrash(id: Long, trashedAtMillis: Long = System.currentTimeMillis())
    suspend fun restoreFromTrash(id: Long, updatedAtMillis: Long = System.currentTimeMillis())
    suspend fun deletePermanently(id: Long)
}

