package com.prem.tejas.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentFormatSupportTest {

    @Test
    fun `resolveFormat supports all required extensions even with generic MIME`() {
        val required = listOf("pdf", "doc", "docx", "txt", "rtf", "xls", "xlsx", "ppt", "pptx", "csv")
        for (ext in required) {
            val resolved = DocumentFormatSupport.resolveFormat("sample.$ext", "application/octet-stream")
            assertTrue("Expected $ext to be supported", resolved.isSupported)
            assertEquals(ext, resolved.extension)
            assertTrue(resolved.mimeType.isNotBlank())
            assertFalse(resolved.mimeType == "application/octet-stream")
        }
    }

    @Test
    fun `resolveFormat resolves extension from MIME when filename lacks extension`() {
        val resolved = DocumentFormatSupport.resolveFormat("Statement", "application/pdf")
        assertTrue(resolved.isSupported)
        assertEquals("pdf", resolved.extension)
        assertEquals("application/pdf", resolved.mimeType)
    }

    @Test
    fun `resolveFormat rejects unsupported formats`() {
        val resolved = DocumentFormatSupport.resolveFormat("archive.zip", "application/zip")
        assertFalse(resolved.isSupported)
        assertEquals("zip", resolved.extension)
    }

    @Test
    fun `sanitizeDisplayName strips directory traversal and control characters`() {
        assertEquals("secret.pdf", DocumentFormatSupport.sanitizeDisplayName("../../etc/../secret.pdf"))
        assertEquals("report.txt", DocumentFormatSupport.sanitizeDisplayName("C:\\Users\\test\\report.txt"))
        assertEquals("document", DocumentFormatSupport.sanitizeDisplayName("   "))
    }

    @Test
    fun `formatFileSize formats bytes KB MB and GB`() {
        assertEquals("512 B", DocumentFormatSupport.formatFileSize(512L))
        assertEquals("2.05 KB", DocumentFormatSupport.formatFileSize(2048L))
        assertEquals("1.57 MB", DocumentFormatSupport.formatFileSize(1_572_864L))
        assertEquals("1.12 GB", DocumentFormatSupport.formatFileSize(1_117_320_736L))
    }
}

