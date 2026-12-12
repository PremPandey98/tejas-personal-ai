package com.prem.tejas.ui.screens.pdfviewer

import android.net.Uri
import com.prem.tejas.data.pdf.PdfDocumentSession
import com.prem.tejas.data.pdf.PdfOpenResult
import com.prem.tejas.data.pdf.PdfRenderResult
import com.prem.tejas.data.pdf.PdfRenderedPage
import com.prem.tejas.data.pdf.PdfRendererEngine
import com.prem.tejas.domain.model.Document
import com.prem.tejas.domain.model.DocumentCategory
import com.prem.tejas.domain.model.DocumentImportOutcome
import com.prem.tejas.domain.model.DocumentImportProgress
import com.prem.tejas.domain.model.PdfFitMode
import com.prem.tejas.domain.model.PdfViewerError
import com.prem.tejas.domain.repository.DocumentRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PdfViewerViewModelTest {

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
    fun `missing document record and non-pdf document produce friendly errors`() = runTest {
        val txtDoc = sampleDoc(id = 2L, ext = "txt", mime = "text/plain")
        val repo = FakeDocumentRepo(listOf(txtDoc))
        val engine = FakePdfRendererEngine()
        val vm = PdfViewerViewModel(repo, engine)

        vm.loadDocument(999L)
        advanceUntilIdle()
        assertEquals(PdfViewerError.DocumentNotFound, vm.uiState.value.error)

        vm.loadDocument(2L)
        advanceUntilIdle()
        assertEquals(PdfViewerError.NotAPdf, vm.uiState.value.error)
    }

    @Test
    fun `missing corrupted and encrypted pdf open failures surface accurate errors`() = runTest {
        val pdfDoc = sampleDoc(id = 1L, ext = "pdf", mime = "application/pdf")
        val repo = FakeDocumentRepo(listOf(pdfDoc))
        val engine = FakePdfRendererEngine()
        val vm = PdfViewerViewModel(repo, engine)

        engine.nextOpenResult = PdfOpenResult.Failure(PdfViewerError.MissingFile)
        vm.loadDocument(1L)
        advanceUntilIdle()
        assertEquals(PdfViewerError.MissingFile, vm.uiState.value.error)

        engine.nextOpenResult = PdfOpenResult.Failure(PdfViewerError.EncryptedOrPasswordProtected)
        vm.retry()
        advanceUntilIdle()
        assertEquals(PdfViewerError.EncryptedOrPasswordProtected, vm.uiState.value.error)

        engine.nextOpenResult = PdfOpenResult.Failure(PdfViewerError.CorruptedOrInvalid())
        vm.retry()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.error is PdfViewerError.CorruptedOrInvalid)
    }

    @Test
    fun `multi-page navigation go-to-page zoom fit-mode and session cleanup work`() = runTest {
        val pdfDoc = sampleDoc(id = 1L, ext = "pdf", mime = "application/pdf")
        val repo = FakeDocumentRepo(listOf(pdfDoc))
        val session = FakePdfSession(pageCount = 4)
        val engine = FakePdfRendererEngine().apply {
            nextOpenResult = PdfOpenResult.Success(session)
        }
        val vm = PdfViewerViewModel(repo, engine)

        vm.loadDocument(1L)
        advanceUntilIdle()

        assertNull(vm.uiState.value.error)
        assertEquals(4, vm.uiState.value.pageCount)
        assertEquals(1, vm.uiState.value.currentPageNumber)
        assertFalse(vm.uiState.value.canGoPrevious)
        assertTrue(vm.uiState.value.canGoNext)
        assertEquals(0, vm.uiState.value.renderedPage?.pageIndex)

        // Next page
        vm.goToNextPage()
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.currentPageNumber)
        assertTrue(vm.uiState.value.canGoPrevious)

        // Go-to-page validation & jump
        vm.openGoToPageDialog()
        vm.onGoToPageInputChanged("9")
        vm.confirmGoToPage()
        assertNotNull(vm.uiState.value.goToPageError)

        vm.onGoToPageInputChanged("4")
        vm.confirmGoToPage()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.showGoToPageDialog)
        assertEquals(4, vm.uiState.value.currentPageNumber)
        assertFalse(vm.uiState.value.canGoNext)

        // Previous page
        vm.goToPreviousPage()
        advanceUntilIdle()
        assertEquals(3, vm.uiState.value.currentPageNumber)

        // Zoom & Fit Mode
        vm.zoomIn()
        assertEquals(1.5f, vm.uiState.value.zoomScale, 0.001f)
        vm.onTransformGesture(2.0f, 30f, 40f, 1000f, 2000f)
        assertEquals(3.0f, vm.uiState.value.zoomScale, 0.001f)
        vm.zoomOut()
        assertEquals(2.5f, vm.uiState.value.zoomScale, 0.001f)
        vm.resetZoom()
        assertEquals(1.0f, vm.uiState.value.zoomScale, 0.001f)

        vm.setFitMode(PdfFitMode.FIT_WIDTH)
        assertEquals(PdfFitMode.FIT_WIDTH, vm.uiState.value.fitMode)

        // Page render failure surfaces RenderFailed
        session.failPageIndex = 0
        vm.goToPageIndex(0)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.error is PdfViewerError.RenderFailed)

        // Switching away / clearing closes session
        vm.loadDocument(999L)
        advanceUntilIdle()
        assertTrue(session.isClosed)
    }

    private fun sampleDoc(id: Long, ext: String, mime: String) = Document(
        id = id,
        title = "Sample $ext",
        originalFileName = "sample.$ext",
        mimeType = mime,
        fileExtension = ext,
        category = DocumentCategory.EDUCATION,
        fileSizeBytes = 1024L,
        sha256Hash = "a".repeat(64),
        localFilePath = "/tmp/sample.$ext",
        sourceDisplayName = "sample.$ext",
        importedAtMillis = 100L,
        updatedAtMillis = 100L,
        isFileMissing = false
    )

    private class FakePdfRendererEngine : PdfRendererEngine {
        var nextOpenResult: PdfOpenResult = PdfOpenResult.Failure(PdfViewerError.MissingFile)
        override suspend fun open(localFilePath: String): PdfOpenResult = nextOpenResult
    }

    private class FakePdfSession(override val pageCount: Int) : PdfDocumentSession {
        var isClosed = false
        var failPageIndex: Int? = null

        override suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): PdfRenderResult {
            if (failPageIndex == pageIndex) {
                return PdfRenderResult.Failure(PdfViewerError.RenderFailed("Render error"))
            }
            return PdfRenderResult.Success(
                PdfRenderedPage(
                    pageIndex = pageIndex,
                    bitmap = null,
                    pageWidthPts = 612,
                    pageHeightPts = 792
                )
            )
        }

        override fun close() {
            isClosed = true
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
}

