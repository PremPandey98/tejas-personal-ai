package com.prem.tejas.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.prem.tejas.data.local.entity.NoteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {

    @Query(
        """
        SELECT * FROM notes
        WHERE is_trashed = 0 AND is_archived = 0
        ORDER BY is_pinned DESC, updated_at_millis DESC, id DESC
        """
    )
    fun observeActiveNotes(): Flow<List<NoteEntity>>

    @Query(
        """
        SELECT * FROM notes
        WHERE is_trashed = 0 AND is_archived = 0 AND is_pinned = 1
        ORDER BY updated_at_millis DESC, id DESC
        """
    )
    fun observePinnedNotes(): Flow<List<NoteEntity>>

    @Query(
        """
        SELECT * FROM notes
        WHERE is_trashed = 0 AND is_archived = 1
        ORDER BY updated_at_millis DESC, id DESC
        """
    )
    fun observeArchivedNotes(): Flow<List<NoteEntity>>

    @Query(
        """
        SELECT * FROM notes
        WHERE is_trashed = 1
        ORDER BY trashed_at_millis DESC, updated_at_millis DESC, id DESC
        """
    )
    fun observeTrashedNotes(): Flow<List<NoteEntity>>

    @Query(
        """
        SELECT notes.* FROM notes
        JOIN notes_fts ON notes.id = notes_fts.rowid
        WHERE notes_fts MATCH :ftsQuery
          AND notes.is_trashed = 0
          AND notes.is_archived = 0
        ORDER BY notes.is_pinned DESC, notes.updated_at_millis DESC, notes.id DESC
        """
    )
    fun searchActiveNotesFts(ftsQuery: String): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): NoteEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(note: NoteEntity): Long

    @Update
    suspend fun update(note: NoteEntity)

    @Query("UPDATE notes SET is_pinned = :isPinned, updated_at_millis = :updatedAtMillis WHERE id = :id")
    suspend fun setPinned(id: Long, isPinned: Boolean, updatedAtMillis: Long)

    @Query(
        """
        UPDATE notes
        SET is_archived = :isArchived,
            is_pinned = CASE WHEN :isArchived = 1 THEN 0 ELSE is_pinned END,
            updated_at_millis = :updatedAtMillis
        WHERE id = :id
        """
    )
    suspend fun setArchived(id: Long, isArchived: Boolean, updatedAtMillis: Long)

    @Query(
        """
        UPDATE notes
        SET is_trashed = 1,
            is_pinned = 0,
            trashed_at_millis = :trashedAtMillis,
            updated_at_millis = :trashedAtMillis
        WHERE id = :id
        """
    )
    suspend fun moveToTrash(id: Long, trashedAtMillis: Long)

    @Query(
        """
        UPDATE notes
        SET is_trashed = 0,
            trashed_at_millis = NULL,
            updated_at_millis = :updatedAtMillis
        WHERE id = :id
        """
    )
    suspend fun restoreFromTrash(id: Long, updatedAtMillis: Long)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteById(id: Long)
}

