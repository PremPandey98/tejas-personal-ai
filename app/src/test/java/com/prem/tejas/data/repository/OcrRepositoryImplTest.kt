package com.prem.tejas.data.repository

import android.graphics.Bitmap
import android.net.Uri
import com.prem.tejas.data.local.dao.OcrDao
import com.prem.tejas.data.local.entity.DocumentOcrPageEntity
import com.prem.tejas.data.local.entity.DocumentOcrStatusEntity
import com.prem.tejas.data.ocr.OcrEngine
import com.prem.tejas.data.ocr.OcrPdfOpener
import com.prem.tejas.data.ocr.OcrPdfSession
import com.prem.tejas.domain.model.Document
import com.prem.tejas.domain.model.DocumentCategory
import com.prem.tejas.domain.model.DocumentImportOutcome
import com.prem.tejas.domain.model.DocumentImportProgress
import com.prem.tejas.domain.model.OcrStatus
import com.prem.tejas.domain.repository.DocumentRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class OcrRepositoryImplTest {

    @Test
    fun `startOcr processes multi-page PDF including blank page and persists results`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = TestScope(dispatcher + SupervisorJob())
        val dao = FakeOcrDao()
        val repo = OcrRepositoryImpl(
            documentRepository = FakeDocumentRepo(listOf(samplePdf(1L))),
            ocrDao = dao,
            pdfOpener = FakePdfOpener(pageCount = 3),
            ocrEngine = FakeOcrEngine(mapOf(0 to "Page one text", 1 to "", 2 to "Page three text")),
            ioDispatcher = dispatcher,
            processingScope = scope
        )

        val started = repo.startOcr(1L)
        assertTrue(started)
        scope.advanceUntilIdle()

        val status = repo.observeOcrStatus(1L).first()
        assertNotNull(status)
        assertEquals(OcrStatus.COMPLETED, status?.status)
        assertEquals(3, status?.totalPages)
        assertEquals(3, status?.processedPages)
        assertEquals(100, status?.progressPercent)

        val pages = repo.observeOcrPages(1L).first()
        assertEquals(3, pages.size)
        assertEquals(1, pages[0].pageNumber)
        assertEquals("Page one text", pages[0].recognizedText)
        assertEquals("", pages[1].recognizedText)
        assertEquals("Page three text", pages[2].recognizedText)
    }

    @Test
    fun `duplicate startOcr while active is rejected and cancelOcr marks CANCELLED`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = TestScope(dispatcher + SupervisorJob())
        val dao = FakeOcrDao()
        val gate = CompletableDeferred<Unit>()
        val repo = OcrRepositoryImpl(
            documentRepository = FakeDocumentRepo(listOf(samplePdf(1L))),
            ocrDao = dao,
            pdfOpener = FakePdfOpener(pageCount = 2),
            ocrEngine = FakeOcrEngine(emptyMap(), blockOnCall = gate),
            ioDispatcher = dispatcher,
            processingScope = scope
        )

        assertTrue(repo.startOcr(1L))
        // Advance just enough to enter runOcrJob and suspend on gate
        scope.testScheduler.runCurrent()
        assertFalse("Duplicate startOcr must be rejected while job is active", repo.startOcr(1L))

        repo.cancelOcr(1L)
        scope.advanceUntilIdle()

        val status = repo.observeOcrStatus(1L).first()
        assertEquals(OcrStatus.CANCELLED, status?.status)
    }

    @Test
    fun `failed OCR sets FAILED status and retryOcr succeeds afterward`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = TestScope(dispatcher + SupervisorJob())
        val dao = FakeOcrDao()
        val opener = FakePdfOpener(pageCount = 2).apply { shouldFailOpen = true }
        val repo = OcrRepositoryImpl(
            documentRepository = FakeDocumentRepo(listOf(samplePdf(1L))),
            ocrDao = dao,
            pdfOpener = opener,
            ocrEngine = FakeOcrEngine(mapOf(0 to "Recovered page 1", 1 to "Recovered page 2")),
            ioDispatcher = dispatcher,
            processingScope = scope
        )

        assertTrue(repo.startOcr(1L))
        scope.advanceUntilIdle()

        val failed = repo.observeOcrStatus(1L).first()
        assertEquals(OcrStatus.FAILED, failed?.status)
        assertTrue(failed?.errorMessage?.contains("Corrupted") == true)

        opener.shouldFailOpen = false
        assertTrue(repo.retryOcr(1L))
        scope.advanceUntilIdle()

        val completed = repo.observeOcrStatus(1L).first()
        assertEquals(OcrStatus.COMPLETED, completed?.status)
        assertEquals(2, repo.observeOcrPages(1L).first().size)
    }

    private fun samplePdf(id: Long) = Document(
        id = id,
        title = "Scanned PDF",
        originalFileName = "scanned.pdf",
        mimeType = "application/pdf",
        fileExtension = "pdf",
        category = DocumentCategory.OTHER,
        fileSizeBytes = 2048L,
        sha256Hash = "a".repeat(64),
        localFilePath = "/tmp/scanned.pdf",
        sourceDisplayName = "scanned.pdf",
        importedAtMillis = 100L,
        updatedAtMillis = 100L
    )

    private class FakePdfOpener(private val pageCount: Int) : OcrPdfOpener {
        var shouldFailOpen = false
        override suspend fun open(localFilePath: String): OcrPdfSession {
            if (shouldFailOpen) throw IOException("Corrupted PDF")
            return object : OcrPdfSession {
                override val pageCount: Int = this@FakePdfOpener.pageCount
                override suspend fun renderPageBitmap(pageIndex: Int, targetWidthPx: Int): Bitmap? = null
                override fun close() {}
            }
        }
    }

    private class FakeOcrEngine(
        private val textByIndex: Map<Int, String>,
        private val blockOnCall: CompletableDeferred<Unit>? = null
    ) : OcrEngine {
        override val engineVersion: String = "fake-ocr-1.0"
        private var callIndex = 0
        override suspend fun recognizeText(bitmap: Bitmap?): String {
            blockOnCall?.await()
            return textByIndex[callIndex++] ?: ""
        }
    }

    private class FakeDocumentRepo(docs: List<Document>) : DocumentRepository {
        private val flow = MutableStateFlow(docs)
        override fun observeDocuments(): Flow<List<Document>> = flow
        override suspend fun getDocumentById(id: Long): Document? = flow.value.firstOrNull { it.id == id }
        override suspend fun findBySha256(sha256Hash: String): Document? = null
        override suspend fun importDocuments(
            uris: List<Uri>,
            defaultCategory: DocumentCategory,
            onProgress: (DocumentImportProgress) -> Unit
        ): List<DocumentImportOutcome> = emptyList()
        override suspend fun renameDocument(id: Long, newTitle: String, updatedAtMillis: Long) {}
        override suspend fun updateCategory(id: Long, category: DocumentCategory, updatedAtMillis: Long) {}
        override suspend fun deleteDocument(id: Long) {}
        override suspend fun verifyFileAvailability(): Int = 0
    }

    private class FakeOcrDao : OcrDao {
        private val statuses = MutableStateFlow<List<DocumentOcrStatusEntity>>(emptyList())
        private val pages = MutableStateFlow<List<DocumentOcrPageEntity>>(emptyList())
        private var nextPageId = 1L

        override fun observeAllStatuses(): Flow<List<DocumentOcrStatusEntity>> = statuses
        override fun observeStatus(documentId: Long): Flow<DocumentOcrStatusEntity?> =
            MutableStateFlow(null).apply {
                // Simple snapshot-backed flow mapped via observeAllStatuses is not needed here since
                // OcrDao.observeStatus is collected via first() after advanceUntilIdle.
            }.let {
                kotlinx.coroutines.flow.flow {
                    statuses.collect { list -> emit(list.firstOrNull { it.documentId == documentId }) }
                }
            }

        override suspend fun getStatus(documentId: Long): DocumentOcrStatusEntity? =
            statuses.value.firstOrNull { it.documentId == documentId }

        override suspend fun upsertStatus(entity: DocumentOcrStatusEntity) {
            statuses.value = statuses.value.filterNot { it.documentId == entity.documentId } + entity
        }

        override fun observePages(documentId: Long): Flow<List<DocumentOcrPageEntity>> =
            kotlinx.coroutines.flow.flow {
                pages.collect { list ->
                    emit(list.filter { it.documentId == documentId }.sortedBy { it.pageNumber })
                }
            }

        override suspend fun getPagesOnce(documentId: Long): List<DocumentOcrPageEntity> =
            pages.value.filter { it.documentId == documentId }.sortedBy { it.pageNumber }

        override suspend fun upsertPage(entity: DocumentOcrPageEntity): Long {
            val id = if (entity.id > 0L) entity.id else nextPageId++
            val saved = entity.copy(id = id)
            pages.value = pages.value.filterNot {
                it.documentId == entity.documentId && it.pageNumber == entity.pageNumber
            } + saved
            return id
        }

        override suspend fun deletePagesForDocument(documentId: Long) {
            pages.value = pages.value.filterNot { it.documentId == documentId }
        }

        override suspend fun deleteStatusForDocument(documentId: Long) {
            statuses.value = statuses.value.filterNot { it.documentId == documentId }
        }
    }
}

