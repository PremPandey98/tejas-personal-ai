package com.prem.tejas.ui.screens.pdfviewer

import com.prem.tejas.data.pdf.PdfDocumentSession
import com.prem.tejas.data.pdf.PdfOpenResult
import com.prem.tejas.data.pdf.PdfRenderResult
import com.prem.tejas.data.pdf.PdfRenderedPage
import com.prem.tejas.data.pdf.PdfRendererEngine
import com.prem.tejas.domain.model.Document
import com.prem.tejas.domain.model.DocumentCategory
import com.prem.tejas.domain.model.DocumentImportOutcome
import com.prem.tejas.domain.model.DocumentImportProgress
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PdfViewerPasswordTest {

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
    fun `protected pdf opens password dialog and unlocks with valid password`() = runTest {
        val engine = FakePasswordPdfEngine(validPassword = "secret")
        val viewModel = PdfViewerViewModel(FakeDocRepo(), engine)

        viewModel.loadDocument(1L)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.showPasswordDialog)
        assertEquals(PdfViewerError.EncryptedOrPasswordProtected, viewModel.uiState.value.error)

        // Wrong password keeps dialog open with error
        viewModel.unlockWithPassword("wrong")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.showPasswordDialog)
        assertEquals(PdfViewerError.IncorrectPassword.message, viewModel.uiState.value.passwordError)

        // Correct password unlocks and loads pages
        viewModel.unlockWithPassword("secret")
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.showPasswordDialog)
        assertNull(viewModel.uiState.value.error)
        assertEquals(3, viewModel.uiState.value.pageCount)
        assertEquals(1, viewModel.uiState.value.currentPageNumber)
    }

    @Test
    fun `multiple incorrect attempts keep retry state active and dismiss clears error`() = runTest {
        val engine = FakePasswordPdfEngine(validPassword = "secret")
        val viewModel = PdfViewerViewModel(FakeDocRepo(), engine)

        viewModel.loadDocument(1L)
        advanceUntilIdle()

        // First wrong attempt
        viewModel.unlockWithPassword("wrong1")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.showPasswordDialog)
        assertFalse(viewModel.uiState.value.isUnlockingPassword)
        assertEquals(PdfViewerError.IncorrectPassword.message, viewModel.uiState.value.passwordError)

        // Second wrong attempt (retry)
        viewModel.unlockWithPassword("wrong2")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.showPasswordDialog)
        assertEquals(PdfViewerError.IncorrectPassword.message, viewModel.uiState.value.passwordError)

        // Dismiss clears passwordError and dialog flag
        viewModel.dismissPasswordPrompt()
        assertFalse(viewModel.uiState.value.showPasswordDialog)
        assertNull(viewModel.uiState.value.passwordError)

        // Re-open prompt clears prior error and allows unlock
        viewModel.showPasswordPrompt()
        assertTrue(viewModel.uiState.value.showPasswordDialog)
        assertNull(viewModel.uiState.value.passwordError)

        viewModel.unlockWithPassword("secret")
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.showPasswordDialog)
        assertNull(viewModel.uiState.value.error)
    }

    private class FakePasswordPdfEngine(
        private val validPassword: String
    ) : PdfRendererEngine {
        override suspend fun open(localFilePath: String): PdfOpenResult =
            PdfOpenResult.Failure(PdfViewerError.EncryptedOrPasswordProtected)

        override suspend fun openWithPassword(
            localFilePath: String,
            password: CharArray
        ): PdfOpenResult {
            val match = String(password) == validPassword
            password.fill('\u0000')
            return if (match) {
                PdfOpenResult.Success(
                    object : PdfDocumentSession {
                        override val pageCount: Int = 3
                        override suspend fun renderPage(
                            pageIndex: Int,
                            targetWidthPx: Int
                        ): PdfRenderResult = PdfRenderResult.Success(
                            PdfRenderedPage(pageIndex, null, 595, 842)
                        )
                        override fun close() = Unit
                    }
                )
            } else {
                PdfOpenResult.Failure(PdfViewerError.IncorrectPassword)
            }
        }
    }

    private class FakeDocRepo : DocumentRepository {
        private val doc = Document(
            id = 1L,
            title = "Protected Statement",
            originalFileName = "protected.pdf",
            mimeType = "application/pdf",
            fileExtension = "pdf",
            category = DocumentCategory.FINANCE,
            fileSizeBytes = 1024L,
            sha256Hash = "hash",
            localFilePath = "/tmp/protected.pdf",
            sourceDisplayName = "protected.pdf",
            importedAtMillis = 100L,
            updatedAtMillis = 100L,
            isFileMissing = false
        )

        override fun observeDocuments(): Flow<List<Document>> = MutableStateFlow(listOf(doc))
        override suspend fun getDocumentById(id: Long): Document? = if (id == 1L) doc else null
        override suspend fun findBySha256(sha256Hash: String): Document? = null
        override suspend fun importDocuments(
            uris: List<android.net.Uri>,
            defaultCategory: DocumentCategory,
            onProgress: (DocumentImportProgress) -> Unit
        ): List<DocumentImportOutcome> = emptyList()
        override suspend fun renameDocument(id: Long, newTitle: String, updatedAtMillis: Long) = Unit
        override suspend fun updateCategory(id: Long, category: DocumentCategory, updatedAtMillis: Long) = Unit
        override suspend fun deleteDocument(id: Long) = Unit
        override suspend fun verifyFileAvailability(): Int = 0
    }
}

