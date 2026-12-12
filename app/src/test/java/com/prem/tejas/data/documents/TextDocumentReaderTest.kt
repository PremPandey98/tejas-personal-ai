package com.prem.tejas.data.documents

import com.prem.tejas.data.storage.PrivateDocumentStorageManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.charset.StandardCharsets

@OptIn(ExperimentalCoroutinesApi::class)
class TextDocumentReaderTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createReader(docsDir: File): TextDocumentReader =
        TextDocumentReader(
            storageManager = PrivateDocumentStorageManager(docsDir),
            ioDispatcher = UnconfinedTestDispatcher()
        )

    @Test
    fun `reads utf8 txt preserving line breaks`() = runTest {
        val docsDir = tempFolder.newFolder("documents")
        val txt = File(docsDir, "sample.txt")
        txt.writeText("Line 1\r\nLine 2\r\nLine 3", StandardCharsets.UTF_8)

        val result = createReader(docsDir).readPreview(txt.absolutePath, "txt", "text/plain")
        assertTrue(result is TextPreviewReadResult.Success)
        val ok = result as TextPreviewReadResult.Success
        assertEquals(TextFormatKind.PLAIN_TEXT, ok.formatKind)
        assertEquals("Line 1\nLine 2\nLine 3", ok.rawText)
        assertFalse(ok.isTruncated)
    }

    @Test
    fun `parses csv rows with quoted commas`() = runTest {
        val docsDir = tempFolder.newFolder("documents")
        val csv = File(docsDir, "ledger.csv")
        csv.writeText("Date,Category,Note,Amount\n2026-12-01,\"Food, Dining\",Lunch,450\n")

        val result = createReader(docsDir).readPreview(csv.absolutePath, "csv", "text/csv")
        assertTrue(result is TextPreviewReadResult.Success)
        val ok = result as TextPreviewReadResult.Success
        assertEquals(TextFormatKind.CSV, ok.formatKind)
        assertEquals(2, ok.csvRows.size)
        assertEquals(listOf("2026-12-01", "Food, Dining", "Lunch", "450"), ok.csvRows[1])
    }

    @Test
    fun `extracts readable text from rtf`() = runTest {
        val docsDir = tempFolder.newFolder("documents")
        val rtf = File(docsDir, "memo.rtf")
        rtf.writeText("{\\rtf1\\ansi{\\fonttbl{\\f0 Arial;}}\\pard Hello TEJAS!\\par Second line.}")

        val result = createReader(docsDir).readPreview(rtf.absolutePath, "rtf", "application/rtf")
        assertTrue(result is TextPreviewReadResult.Success)
        val ok = result as TextPreviewReadResult.Success
        assertEquals(TextFormatKind.RTF, ok.formatKind)
        assertEquals("Hello TEJAS!\nSecond line.", ok.rawText)
    }

    @Test
    fun `empty missing outside-dir and binary files fail cleanly`() = runTest {
        val docsDir = tempFolder.newFolder("documents")
        val reader = createReader(docsDir)

        val emptyFile = File(docsDir, "empty.txt").apply { writeBytes(ByteArray(0)) }
        assertEquals(
            TextPreviewReadResult.Failure(TextPreviewError.EmptyFile),
            reader.readPreview(emptyFile.absolutePath, "txt", "text/plain")
        )

        val missingFile = File(docsDir, "missing.txt")
        assertEquals(
            TextPreviewReadResult.Failure(TextPreviewError.MissingFile),
            reader.readPreview(missingFile.absolutePath, "txt", "text/plain")
        )

        val outsideFile = tempFolder.newFile("outside.txt").apply { writeText("secret") }
        assertEquals(
            TextPreviewReadResult.Failure(TextPreviewError.MissingFile),
            reader.readPreview(outsideFile.absolutePath, "txt", "text/plain")
        )

        val binaryFile = File(docsDir, "corrupt.txt").apply {
            writeBytes(byteArrayOf(0x00, 0x01, 0x02, 0x03, 0x7F))
        }
        assertEquals(
            TextPreviewReadResult.Failure(TextPreviewError.UnsupportedOrBinary),
            reader.readPreview(binaryFile.absolutePath, "txt", "text/plain")
        )
    }

    @Test
    fun `oversized text file is safely bounded and marked truncated`() = runTest {
        val docsDir = tempFolder.newFolder("documents")
        val bigFile = File(docsDir, "big.txt")
        val content = "A".repeat(5000)
        bigFile.writeText(content, StandardCharsets.UTF_8)

        val result = createReader(docsDir).readPreview(
            localFilePath = bigFile.absolutePath,
            fileExtension = "txt",
            mimeType = "text/plain",
            maxPreviewBytes = 1024
        )
        assertTrue(result is TextPreviewReadResult.Success)
        val ok = result as TextPreviewReadResult.Success
        assertTrue(ok.isTruncated)
        assertEquals(1024, ok.previewBytes)
        assertEquals(5000L, ok.totalBytes)
    }
}

