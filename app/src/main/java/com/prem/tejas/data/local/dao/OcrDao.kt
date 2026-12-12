package com.prem.tejas.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.prem.tejas.data.local.entity.DocumentOcrPageEntity
import com.prem.tejas.data.local.entity.DocumentOcrStatusEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface OcrDao {

    @Query("SELECT * FROM document_ocr_status ORDER BY updated_at_millis DESC")
    fun observeAllStatuses(): Flow<List<DocumentOcrStatusEntity>>

    @Query("SELECT * FROM document_ocr_status WHERE document_id = :documentId LIMIT 1")
    fun observeStatus(documentId: Long): Flow<DocumentOcrStatusEntity?>

    @Query("SELECT * FROM document_ocr_status WHERE document_id = :documentId LIMIT 1")
    suspend fun getStatus(documentId: Long): DocumentOcrStatusEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStatus(entity: DocumentOcrStatusEntity)

    @Query("SELECT * FROM document_ocr_pages WHERE document_id = :documentId ORDER BY page_number ASC")
    fun observePages(documentId: Long): Flow<List<DocumentOcrPageEntity>>

    @Query("SELECT * FROM document_ocr_pages WHERE document_id = :documentId ORDER BY page_number ASC")
    suspend fun getPagesOnce(documentId: Long): List<DocumentOcrPageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPage(entity: DocumentOcrPageEntity): Long

    @Query("DELETE FROM document_ocr_pages WHERE document_id = :documentId")
    suspend fun deletePagesForDocument(documentId: Long)

    @Query("DELETE FROM document_ocr_status WHERE document_id = :documentId")
    suspend fun deleteStatusForDocument(documentId: Long)
}

