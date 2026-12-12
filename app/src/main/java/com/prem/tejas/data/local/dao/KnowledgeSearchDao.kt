package com.prem.tejas.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import com.prem.tejas.data.local.entity.DocumentEntity
import com.prem.tejas.data.local.entity.NoteEntity
import com.prem.tejas.domain.model.DocumentCategory
import kotlinx.coroutines.flow.Flow

data class OcrSearchMatchRow(
    val ocrPageId: Long,
    val documentId: Long,
    val documentTitle: String,
    val category: DocumentCategory,
    val isFileMissing: Boolean,
    val pageNumber: Int,
    val recognizedText: String,
    val processedAtMillis: Long
)

@Dao
interface KnowledgeSearchDao {

    @Query(
        """
        SELECT notes.* FROM notes
        INNER JOIN notes_fts ON notes.id = notes_fts.rowid
        WHERE notes_fts MATCH :ftsQuery
          AND notes.is_trashed = 0
          AND notes.is_archived = 0
        ORDER BY notes.is_pinned DESC, notes.updated_at_millis DESC
        LIMIT :limit
        """
    )
    suspend fun searchActiveNotesFts(ftsQuery: String, limit: Int = 50): List<NoteEntity>

    @Query(
        """
        SELECT * FROM notes
        WHERE is_trashed = 0
          AND is_archived = 0
          AND (
              tags LIKE :likePattern ESCAPE '\'
              OR category LIKE :likePattern ESCAPE '\'
          )
        ORDER BY is_pinned DESC, updated_at_millis DESC
        LIMIT :limit
        """
    )
    suspend fun searchActiveNotesByTagOrCategory(
        likePattern: String,
        limit: Int = 50
    ): List<NoteEntity>

    @Query(
        """
        SELECT * FROM documents
        WHERE title LIKE :likePattern ESCAPE '\'
           OR original_file_name LIKE :likePattern ESCAPE '\'
           OR COALESCE(source_display_name, '') LIKE :likePattern ESCAPE '\'
           OR category LIKE :likePattern ESCAPE '\'
           OR file_extension LIKE :likePattern ESCAPE '\'
           OR mime_type LIKE :likePattern ESCAPE '\'
        ORDER BY updated_at_millis DESC
        LIMIT :limit
        """
    )
    suspend fun searchDocumentsMetadata(
        likePattern: String,
        limit: Int = 50
    ): List<DocumentEntity>

    @Query(
        """
        SELECT
            p.id AS ocrPageId,
            p.document_id AS documentId,
            d.title AS documentTitle,
            d.category AS category,
            d.is_file_missing AS isFileMissing,
            p.page_number AS pageNumber,
            p.recognized_text AS recognizedText,
            p.processed_at_millis AS processedAtMillis
        FROM document_ocr_pages AS p
        INNER JOIN document_ocr_pages_fts ON p.id = document_ocr_pages_fts.rowid
        INNER JOIN documents AS d ON d.id = p.document_id
        WHERE document_ocr_pages_fts MATCH :ftsQuery
          AND TRIM(p.recognized_text) != ''
        ORDER BY p.processed_at_millis DESC, p.page_number ASC
        LIMIT :limit
        """
    )
    suspend fun searchOcrPagesFts(
        ftsQuery: String,
        limit: Int = 60
    ): List<OcrSearchMatchRow>

    @Query("SELECT COUNT(*) FROM notes WHERE is_trashed = 0 AND is_archived = 0")
    fun observeActiveNoteCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM documents")
    fun observeDocumentCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM document_ocr_pages WHERE TRIM(recognized_text) != ''")
    fun observeOcrIndexedPageCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM document_ocr_status WHERE status = 'COMPLETED'")
    fun observeOcrCompletedDocumentCount(): Flow<Int>
}

