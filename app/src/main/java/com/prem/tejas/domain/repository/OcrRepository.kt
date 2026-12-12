package com.prem.tejas.domain.repository

import com.prem.tejas.domain.model.OcrDocumentSummary
import com.prem.tejas.domain.model.OcrPageResult
import kotlinx.coroutines.flow.Flow

interface OcrRepository {
    fun observeAllOcrStatuses(): Flow<List<OcrDocumentSummary>>
    fun observeOcrStatus(documentId: Long): Flow<OcrDocumentSummary?>
    fun observeOcrPages(documentId: Long): Flow<List<OcrPageResult>>
    suspend fun startOcr(documentId: Long): Boolean
    suspend fun startOcrWithPassword(documentId: Long, password: CharArray): Boolean =
        startOcr(documentId)
    suspend fun cancelOcr(documentId: Long)
    suspend fun retryOcr(documentId: Long): Boolean
    suspend fun clearOcrResults(documentId: Long)
}

