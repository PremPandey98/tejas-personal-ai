package com.prem.tejas.data.mapper

import com.prem.tejas.data.local.entity.DocumentEntity
import com.prem.tejas.domain.model.Document
import com.prem.tejas.domain.model.DocumentCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentMapperTest {

    @Test
    fun `toDomain and toEntity preserve all metadata fields`() {
        val domain = Document(
            id = 7L,
            title = "  Tax Return 2026  ",
            originalFileName = "tax_2026.pdf",
            mimeType = "application/pdf",
            fileExtension = "pdf",
            category = DocumentCategory.FINANCE,
            fileSizeBytes = 24576L,
            sha256Hash = "a".repeat(64),
            localFilePath = "/data/user/0/com.prem.tejas/files/documents/aaa.pdf",
            sourceDisplayName = "tax_2026.pdf",
            importedAtMillis = 1700000000000L,
            updatedAtMillis = 1700000500000L,
            isFileMissing = true
        )

        val entity = DocumentMapper.toEntity(domain)
        assertEquals("Tax Return 2026", entity.title)
        assertEquals(DocumentCategory.FINANCE, entity.category)
        assertTrue(entity.isFileMissing)

        val mappedBack = DocumentMapper.toDomain(entity)
        assertEquals(domain.copy(title = "Tax Return 2026"), mappedBack)
    }

    @Test
    fun `toDomain maps entity directly`() {
        val entity = DocumentEntity(
            id = 1L,
            title = "Syllabus",
            originalFileName = "syllabus.docx",
            mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            fileExtension = "docx",
            category = DocumentCategory.EDUCATION,
            fileSizeBytes = 1024L,
            sha256Hash = "b".repeat(64),
            localFilePath = "/tmp/bbb.docx",
            sourceDisplayName = null,
            importedAtMillis = 100L,
            updatedAtMillis = 200L,
            isFileMissing = false
        )
        val domain = DocumentMapper.toDomain(entity)
        assertEquals("Syllabus", domain.title)
        assertEquals(DocumentCategory.EDUCATION, domain.category)
        assertEquals(null, domain.sourceDisplayName)
    }
}

