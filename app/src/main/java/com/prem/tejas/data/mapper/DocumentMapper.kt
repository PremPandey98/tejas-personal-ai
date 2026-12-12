package com.prem.tejas.data.mapper

import com.prem.tejas.data.local.entity.DocumentEntity
import com.prem.tejas.domain.model.Document

object DocumentMapper {

    fun toDomain(entity: DocumentEntity): Document = Document(
        id = entity.id,
        title = entity.title,
        originalFileName = entity.originalFileName,
        mimeType = entity.mimeType,
        fileExtension = entity.fileExtension,
        category = entity.category,
        fileSizeBytes = entity.fileSizeBytes,
        sha256Hash = entity.sha256Hash,
        localFilePath = entity.localFilePath,
        sourceDisplayName = entity.sourceDisplayName,
        importedAtMillis = entity.importedAtMillis,
        updatedAtMillis = entity.updatedAtMillis,
        isFileMissing = entity.isFileMissing
    )

    fun toEntity(domain: Document): DocumentEntity = DocumentEntity(
        id = domain.id,
        title = domain.title.trim(),
        originalFileName = domain.originalFileName,
        mimeType = domain.mimeType,
        fileExtension = domain.fileExtension,
        category = domain.category,
        fileSizeBytes = domain.fileSizeBytes,
        sha256Hash = domain.sha256Hash,
        localFilePath = domain.localFilePath,
        sourceDisplayName = domain.sourceDisplayName,
        importedAtMillis = domain.importedAtMillis,
        updatedAtMillis = domain.updatedAtMillis,
        isFileMissing = domain.isFileMissing
    )
}

