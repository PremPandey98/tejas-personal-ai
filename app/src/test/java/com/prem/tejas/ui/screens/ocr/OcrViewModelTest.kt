package com.prem.tejas.ui.screens.ocr

import android.net.Uri
import com.prem.tejas.domain.model.Document
import com.prem.tejas.domain.model.DocumentCategory
import com.prem.tejas.domain.model.DocumentImportOutcome
import com.prem.tejas.domain.model.DocumentImportProgress
import com.prem.tejas.domain.model.OcrDocumentSummary
import com.prem.tejas.domain.model.OcrPageResult
import com.prem.tejas.domain.model.OcrStatus
import com.prem.tejas.domain.repository.DocumentRepository
import com.prem.tejas.domain.repository.OcrRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OcrViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `hub filters only PDFs and detail actions update state and combined text`() = runTest {
        val pdf = Document(
            id = 1L,
            title = "Scan",
            originalFileName = "scan.pdf",
            mimeType = "application/pdf",
            fileExtension = "pdf",
            category = DocumentCategory.OTHER,
            fileSizeBytes = 100L,
            sha256Hash = "a".repeat(64),
            localFilePath = "/tmp/scan.pdf",
            sourceDisplayName = "scan.pdf",
            importedAtMillis = 10L,
            updatedAtMillis = 10L
        )
        val txt = pdf.copy(id = 2L, title = "Note", originalFileName = "note.txt", fileExtension = "txt", mimeType = "text/plain")
        val ocrRepo = FakeOcrRepo()
        val viewModel = OcrViewModel(FakeDocRepo(listOf(pdf, txt)), ocrRepo)
        val collector = backgroundScope.launch(testDispatcher) { viewModel.uiState.collect() }
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.pdfOverviewItems.size)
        assertEquals("Scan", viewModel.uiState.value.pdfOverviewItems.first().document.title)

        viewModel.setDocumentId(1L)
        viewModel.startOcr()
        advanceUntilIdle()

        assertEquals(OcrStatus.COMPLETED, viewModel.uiState.value.summary?.status)
        assertEquals(2, viewModel.uiState.value.pages.size)

        val combined = viewModel.buildCombinedText(viewModel.uiState.value.pages)
        assertTrue(combined.contains("--- Page 1 ---"))
        assertTrue(combined.contains("Hello TEJAS"))

        viewModel.cancelOcr()
        advanceUntilIdle()
        assertEquals(OcrStatus.CANCELLED, viewModel.uiState.value.summary?.status)

        viewModel.retryOcr()
        advanceUntilIdle()
        assertEquals(OcrStatus.COMPLETED, viewModel.uiState.value.summary?.status)

        collector.cancel()
    }

    private class FakeDocRepo(docs: List<Document>) : DocumentRepository {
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

    private class FakeOcrRepo : OcrRepository {
        private val statuses = MutableStateFlow<List<OcrDocumentSummary>>(emptyList())
        private val pages = MutableStateFlow<List<OcrPageResult>>(emptyList())

        override fun observeAllOcrStatuses(): Flow<List<OcrDocumentSummary>> = statuses
        override fun observeOcrStatus(documentId: Long): Flow<OcrDocumentSummary?> =
            statuses.map { list -> list.firstOrNull { it.documentId == documentId } }
        override fun observeOcrPages(documentId: Long): Flow<List<OcrPageResult>> =
            pages.map { list -> list.filter { it.documentId == documentId } }

        override suspend fun startOcr(documentId: Long): Boolean {
            statuses.value = listOf(
                OcrDocumentSummary(
                    documentId = documentId,
                    status = OcrStatus.COMPLETED,
                    currentPage = 2,
                    totalPages = 2,
                    processedPages = 2,
                    updatedAtMillis = 500L,
                    engineVersion = "mlkit"
                )
            )
            pages.value = listOf(
                OcrPageResult(1L, documentId, 1, "Hello TEJAS", 500L, "mlkit"),
                OcrPageResult(2L, documentId, 2, "", 500L, "mlkit")
            )
            return true
        }

        override suspend fun cancelOcr(documentId: Long) {
            statuses.value = listOf(
                OcrDocumentSummary(documentId = documentId, status = OcrStatus.CANCELLED)
            )
        }

        override suspend fun retryOcr(documentId: Long): Boolean = startOcr(documentId)
        override suspend fun clearOcrResults(documentId: Long) {}
    }
}

