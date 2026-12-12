package com.prem.tejas.data.mapper

import com.prem.tejas.data.local.entity.DocumentOcrPageEntity
import com.prem.tejas.data.local.entity.DocumentOcrStatusEntity
import com.prem.tejas.domain.model.OcrDocumentSummary
import com.prem.tejas.domain.model.OcrPageResult

object OcrMapper {

    fun toDomain(entity: DocumentOcrStatusEntity): OcrDocumentSummary = OcrDocumentSummary(
        documentId = entity.documentId,
        status = entity.status,
        currentPage = entity.currentPage,
        totalPages = entity.totalPages,
        processedPages = entity.processedPages,
        errorMessage = entity.errorMessage,
        updatedAtMillis = entity.updatedAtMillis,
        engineVersion = entity.engineVersion
    )

    fun toDomain(entity: DocumentOcrPageEntity): OcrPageResult = OcrPageResult(
        id = entity.id,
        documentId = entity.documentId,
        pageNumber = entity.pageNumber,
        recognizedText = entity.recognizedText,
        processedAtMillis = entity.processedAtMillis,
        engineVersion = entity.engineVersion
    )
}

