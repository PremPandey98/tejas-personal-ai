package com.prem.tejas.domain.repository

import android.net.Uri
import com.prem.tejas.domain.model.Document
import com.prem.tejas.domain.model.DocumentCategory
import com.prem.tejas.domain.model.DocumentImportOutcome
import com.prem.tejas.domain.model.DocumentImportProgress
import kotlinx.coroutines.flow.Flow

interface DocumentRepository {
    fun observeDocuments(): Flow<List<Document>>
    suspend fun getDocumentById(id: Long): Document?
    suspend fun findBySha256(sha256Hash: String): Document?
    suspend fun importDocuments(
        uris: List<Uri>,
        defaultCategory: DocumentCategory,
        onProgress: (DocumentImportProgress) -> Unit = {}
    ): List<DocumentImportOutcome>
    suspend fun renameDocument(id: Long, newTitle: String, updatedAtMillis: Long = System.currentTimeMillis())
    suspend fun updateCategory(id: Long, category: DocumentCategory, updatedAtMillis: Long = System.currentTimeMillis())
    suspend fun deleteDocument(id: Long)
    suspend fun verifyFileAvailability(): Int
}

