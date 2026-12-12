package com.prem.tejas.data.repository

import android.net.Uri
import com.prem.tejas.data.local.dao.DocumentDao
import com.prem.tejas.data.local.entity.DocumentEntity
import com.prem.tejas.data.storage.PrivateDocumentStorageManager
import com.prem.tejas.domain.model.DocumentCategory
import com.prem.tejas.domain.model.DocumentImportOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files

@OptIn(ExperimentalCoroutinesApi::class)
class DocumentRepositoryImplTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var tempRoot: File
    private lateinit var documentsDir: File
    private lateinit var storageManager: PrivateDocumentStorageManager
    private lateinit var fakeDao: FakeDocumentDao

    @Before
    fun setUp() {
        tempRoot = Files.createTempDirectory("tejas_doc_repo_test").toFile()
        documentsDir = File(tempRoot, "documents")
        storageManager = PrivateDocumentStorageManager(documentsDir)
        fakeDao = FakeDocumentDao()
    }

    @After
    fun tearDown() {
        tempRoot.deleteRecursively()
    }

    @Test
    fun `importDocuments handles multi-file batch with duplicate and partial failure`() = runTest {
        val entries = listOf(
            Pair(
                DocumentRepositoryImpl.UriMetadata("syllabus.pdf", 12L, "application/pdf"),
                "PDF-CONTENT!".toByteArray()
            ),
            Pair(
                DocumentRepositoryImpl.UriMetadata("syllabus_copy.pdf", 12L, "application/pdf"),
                "PDF-CONTENT!".toByteArray()
            ),
            Pair(
                DocumentRepositoryImpl.UriMetadata("archive.zip", 10L, "application/zip"),
                "ZIPDATA123".toByteArray()
            ),
            Pair(
                DocumentRepositoryImpl.UriMetadata("broken.txt", 10L, "text/plain"),
                null
            ),
            Pair(
                DocumentRepositoryImpl.UriMetadata("notes.txt", 9L, "text/plain"),
                "TXT-NOTES".toByteArray()
            )
        )

        val repo = createRepository(entries)
        val uris = List(entries.size) { Uri.EMPTY }
        val outcomes = repo.importDocuments(uris, DocumentCategory.EDUCATION)

        assertEquals(5, outcomes.size)
        assertTrue(outcomes[0] is DocumentImportOutcome.Imported)
        assertTrue(outcomes[1] is DocumentImportOutcome.Duplicate)
        assertTrue(outcomes[2] is DocumentImportOutcome.UnsupportedFormat)
        assertTrue(outcomes[3] is DocumentImportOutcome.Failed)
        assertTrue(outcomes[4] is DocumentImportOutcome.Imported)

        val stored = repo.observeDocuments().first()
        assertEquals(2, stored.size)
        assertEquals(DocumentCategory.EDUCATION, stored.first().category)
        assertTrue(documentsDir.listFiles().orEmpty().none { it.name.endsWith(".part") })
    }

    @Test
    fun `importDocuments propagates CancellationException and cleans up temp file`() = runTest {
        val cancellingStream = object : InputStream() {
            override fun read(): Int = throw CancellationException("User cancelled")
        }
        val repo = DocumentRepositoryImpl(
            documentDao = fakeDao,
            storageManager = storageManager,
            ioDispatcher = testDispatcher,
            metadataReader = {
                DocumentRepositoryImpl.UriMetadata("large.pdf", 100L, "application/pdf")
            },
            streamOpener = { cancellingStream }
        )

        var caughtCancellation = false
        try {
            repo.importDocuments(listOf(Uri.EMPTY), DocumentCategory.WORK)
        } catch (_: CancellationException) {
            caughtCancellation = true
        }

        assertTrue(caughtCancellation)
        assertTrue(repo.observeDocuments().first().isEmpty())
        assertTrue(documentsDir.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun `rename updateCategory verifyFileAvailability and deleteDocument work end-to-end`() = runTest {
        val repo = createRepository(
            listOf(
                Pair(
                    DocumentRepositoryImpl.UriMetadata("report.txt", 11L, "text/plain"),
                    "REPORT-BODY".toByteArray()
                )
            )
        )

        val imported = (repo.importDocuments(listOf(Uri.EMPTY), DocumentCategory.PERSONAL)
            .first() as DocumentImportOutcome.Imported).document

        repo.renameDocument(imported.id, "Q4 Financial Report")
        repo.updateCategory(imported.id, DocumentCategory.FINANCE)
        val updated = repo.getDocumentById(imported.id)!!
        assertEquals("Q4 Financial Report", updated.title)
        assertEquals(DocumentCategory.FINANCE, updated.category)

        // Simulate missing physical file
        assertTrue(File(updated.localFilePath).delete())
        val missingCount = repo.verifyFileAvailability()
        assertEquals(1, missingCount)
        assertTrue(repo.getDocumentById(imported.id)!!.isFileMissing)

        // Deleting a document whose file is already missing succeeds cleanly
        repo.deleteDocument(imported.id)
        assertNull(repo.getDocumentById(imported.id))
    }

    @Test
    fun `deleteDocument rolls back DB record when physical file deletion fails`() = runTest {
        val repo = createRepository(
            listOf(
                Pair(
                    DocumentRepositoryImpl.UriMetadata("locked.txt", 6L, "text/plain"),
                    "LOCKED".toByteArray()
                )
            )
        )
        val imported = (repo.importDocuments(listOf(Uri.EMPTY), DocumentCategory.WORK)
            .first() as DocumentImportOutcome.Imported).document

        // Replace the target path with a non-empty directory so File.delete() returns false portably
        val targetFile = File(imported.localFilePath)
        assertTrue(targetFile.delete())
        assertTrue(targetFile.mkdirs())
        File(targetFile, "blocker.tmp").writeText("block")

        var failed = false
        try {
            repo.deleteDocument(imported.id)
        } catch (_: IOException) {
            failed = true
        }

        assertTrue("Expected IOException when physical file cannot be deleted", failed)
        val preserved = repo.getDocumentById(imported.id)
        assertNotNull("DB record must be preserved if physical file deletion fails", preserved)
    }

    private fun createRepository(
        entries: List<Pair<DocumentRepositoryImpl.UriMetadata, ByteArray?>>
    ): DocumentRepositoryImpl {
        var metaIndex = 0
        var activeIndex = -1
        return DocumentRepositoryImpl(
            documentDao = fakeDao,
            storageManager = storageManager,
            ioDispatcher = testDispatcher,
            metadataReader = {
                activeIndex = metaIndex++
                entries.getOrNull(activeIndex)?.first
                    ?: DocumentRepositoryImpl.UriMetadata(null, null, null)
            },
            streamOpener = {
                entries.getOrNull(activeIndex)?.second?.let { ByteArrayInputStream(it) }
            }
        )
    }

    private class FakeDocumentDao : DocumentDao {
        private val items = MutableStateFlow<List<DocumentEntity>>(emptyList())
        private var nextId = 1L

        override fun observeAll(): Flow<List<DocumentEntity>> = items

        override suspend fun getAllOnce(): List<DocumentEntity> = items.value

        override suspend fun getById(id: Long): DocumentEntity? =
            items.value.firstOrNull { it.id == id }

        override suspend fun getBySha256(sha256Hash: String): DocumentEntity? =
            items.value.firstOrNull { it.sha256Hash == sha256Hash }

        override suspend fun insert(entity: DocumentEntity): Long {
            val id = if (entity.id > 0L) entity.id else nextId++
            val saved = entity.copy(id = id)
            items.value = items.value + saved
            return id
        }

        override suspend fun rename(id: Long, newTitle: String, updatedAtMillis: Long) {
            items.value = items.value.map {
                if (it.id == id) it.copy(title = newTitle, updatedAtMillis = updatedAtMillis) else it
            }
        }

        override suspend fun updateCategory(id: Long, category: DocumentCategory, updatedAtMillis: Long) {
            items.value = items.value.map {
                if (it.id == id) it.copy(category = category, updatedAtMillis = updatedAtMillis) else it
            }
        }

        override suspend fun updateMissingStatus(id: Long, isFileMissing: Boolean) {
            items.value = items.value.map {
                if (it.id == id) it.copy(isFileMissing = isFileMissing) else it
            }
        }

        override suspend fun deleteById(id: Long) {
            items.value = items.value.filterNot { it.id == id }
        }
    }
}

