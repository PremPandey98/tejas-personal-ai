package com.prem.tejas.data.storage

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.security.MessageDigest

class PrivateDocumentStorageManagerTest {

    private lateinit var tempRoot: File
    private lateinit var documentsDir: File
    private lateinit var storageManager: PrivateDocumentStorageManager

    @Before
    fun setUp() {
        tempRoot = Files.createTempDirectory("tejas_doc_storage_test").toFile()
        documentsDir = File(tempRoot, "documents")
        storageManager = PrivateDocumentStorageManager(documentsDir)
    }

    @After
    fun tearDown() {
        tempRoot.deleteRecursively()
    }

    @Test
    fun `stageImport computes exact SHA-256 and promoteTempFile moves atomically`() {
        val payload = "TEJAS offline private document content".toByteArray()
        val expectedHash = MessageDigest.getInstance("SHA-256")
            .digest(payload)
            .joinToString("") { "%02x".format(it) }

        val staged = storageManager.stageImport(ByteArrayInputStream(payload))
        assertEquals(payload.size.toLong(), staged.bytesCopied)
        assertEquals(expectedHash, staged.sha256Hash)
        assertTrue(staged.tempFile.exists())

        val promoted = storageManager.promoteTempFile(staged.tempFile, staged.sha256Hash, "txt")
        assertFalse(staged.tempFile.exists())
        assertTrue(promoted.exists())
        assertEquals(payload.toList(), promoted.readBytes().toList())
        assertTrue(storageManager.fileExists(promoted.absolutePath))

        assertTrue(storageManager.deleteFile(promoted.absolutePath))
        assertFalse(storageManager.fileExists(promoted.absolutePath))
    }

    @Test
    fun `stageImport cleans up temporary file when input stream fails`() {
        val failingStream = object : InputStream() {
            var calls = 0
            override fun read(): Int {
                calls++
                if (calls > 5) throw IOException("Simulated read failure")
                return 'A'.code
            }
        }

        try {
            storageManager.stageImport(failingStream)
        } catch (_: IOException) {
            // Expected
        }

        val remainingFiles = documentsDir.listFiles().orEmpty()
        assertTrue("Temp file should be cleaned up on failure", remainingFiles.isEmpty())
    }

    @Test
    fun `fileExists and deleteFile reject paths outside private documents directory`() {
        val outsideFile = File(tempRoot, "unrelated.txt").apply { writeText("keep me") }
        assertFalse(storageManager.fileExists(outsideFile.absolutePath))
        assertFalse(storageManager.deleteFile(outsideFile.absolutePath))
        assertTrue("Unrelated file outside documentsDir must not be deleted", outsideFile.exists())
    }
}

