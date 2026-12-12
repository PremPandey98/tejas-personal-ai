package com.prem.tejas.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.prem.tejas.data.local.entity.DocumentEntity
import com.prem.tejas.domain.model.DocumentCategory
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {

    @Query("SELECT * FROM documents ORDER BY imported_at_millis DESC, id DESC")
    fun observeAll(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents")
    suspend fun getAllOnce(): List<DocumentEntity>

    @Query("SELECT * FROM documents WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): DocumentEntity?

    @Query("SELECT * FROM documents WHERE sha256_hash = :sha256Hash LIMIT 1")
    suspend fun getBySha256(sha256Hash: String): DocumentEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: DocumentEntity): Long

    @Query("UPDATE documents SET title = :newTitle, updated_at_millis = :updatedAtMillis WHERE id = :id")
    suspend fun rename(id: Long, newTitle: String, updatedAtMillis: Long)

    @Query("UPDATE documents SET category = :category, updated_at_millis = :updatedAtMillis WHERE id = :id")
    suspend fun updateCategory(id: Long, category: DocumentCategory, updatedAtMillis: Long)

    @Query("UPDATE documents SET is_file_missing = :isFileMissing WHERE id = :id")
    suspend fun updateMissingStatus(id: Long, isFileMissing: Boolean)

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun deleteById(id: Long)
}

