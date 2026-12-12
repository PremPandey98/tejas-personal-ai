package com.prem.tejas.ui.screens.documents

import android.net.Uri
import com.prem.tejas.data.documents.DocumentExternalLauncher
import com.prem.tejas.data.documents.ExternalOpenResult
import com.prem.tejas.domain.model.Document
import com.prem.tejas.domain.model.DocumentCategory
import com.prem.tejas.domain.model.DocumentFormatSupport
import com.prem.tejas.domain.model.DocumentImportOutcome
import com.prem.tejas.domain.model.DocumentImportProgress
import com.prem.tejas.domain.repository.DocumentRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DocumentFormatOpeningTest {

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
    fun `resolveOpenMode routes pdf text and office formats accurately`() {
        assertEquals(
            DocumentFormatSupport.OpenMode.PDF_VIEWER,
            DocumentFormatSupport.resolveOpenMode("pdf", "application/pdf")
        )
        assertEquals(
            DocumentFormatSupport.OpenMode.TEXT_PREVIEW,
            DocumentFormatSupport.resolveOpenMode("txt", "text/plain")
        )
        assertEquals(
            DocumentFormatSupport.OpenMode.TEXT_PREVIEW,
            DocumentFormatSupport.resolveOpenMode("csv", "text/csv")
        )
        assertEquals(
            DocumentFormatSupport.OpenMode.TEXT_PREVIEW,
            DocumentFormatSupport.resolveOpenMode("rtf", "application/rtf")
        )
        assertEquals(
            DocumentFormatSupport.OpenMode.EXTERNAL_VIEWER,
            DocumentFormatSupport.resolveOpenMode(
                "docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            )
        )
        assertEquals(
            DocumentFormatSupport.OpenMode.EXTERNAL_VIEWER,
            DocumentFormatSupport.resolveOpenMode(
                "xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            )
        )
        assertEquals(
            DocumentFormatSupport.OpenMode.EXTERNAL_VIEWER,
            DocumentFormatSupport.resolveOpenMode(
                "pptx",
                "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            )
        )
    }

    @Test
    fun `openExternalDocument handles missing viewer and missing file safely`() = runTest {
        val docx = sampleDoc("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document")
        val xlsx = sampleDoc("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")

        val noViewerLauncher = object : DocumentExternalLauncher {
            override fun openDocumentExternally(document: Document): ExternalOpenResult =
                if (document.fileExtension == "docx") {
                    ExternalOpenResult.NoCompatibleViewer("docx", document.mimeType)
                } else {
                    ExternalOpenResult.MissingFile
                }
        }

        val viewModel = DocumentsViewModel(FakeRepo(listOf(docx, xlsx)), noViewerLauncher)
        val collector = backgroundScope.launch(testDispatcher) { viewModel.uiState.collect() }
        advanceUntilIdle()

        viewModel.openExternalDocument(docx)
        assertTrue(viewModel.uiState.value.errorMessage?.contains("No compatible app") == true)
        viewModel.dismissError()
        assertNull(viewModel.uiState.value.errorMessage)

        viewModel.openExternalDocument(xlsx)
        assertTrue(viewModel.uiState.value.errorMessage?.contains("missing") == true)

        collector.cancel()
    }

    private fun sampleDoc(ext: String, mime: String) = Document(
        id = if (ext == "docx") 1L else 2L,
        title = "Sample $ext",
        originalFileName = "sample.$ext",
        mimeType = mime,
        fileExtension = ext,
        category = DocumentCategory.WORK,
        fileSizeBytes = 2048L,
        sha256Hash = "a".repeat(64),
        localFilePath = "/tmp/sample.$ext",
        sourceDisplayName = "sample.$ext",
        importedAtMillis = 100L,
        updatedAtMillis = 100L,
        isFileMissing = false
    )

    private class FakeRepo(docs: List<Document>) : DocumentRepository {
        private val flow = MutableStateFlow(docs)
        override fun observeDocuments(): Flow<List<Document>> = flow
        override suspend fun getDocumentById(id: Long): Document? = flow.value.firstOrNull { it.id == id }
        override suspend fun findBySha256(sha256Hash: String): Document? = null
        override suspend fun importDocuments(
            uris: List<Uri>,
            defaultCategory: DocumentCategory,
            onProgress: (DocumentImportProgress) -> Unit
        ): List<DocumentImportOutcome> = emptyList()
        override suspend fun renameDocument(id: Long, newTitle: String, updatedAtMillis: Long) = Unit
        override suspend fun updateCategory(id: Long, category: DocumentCategory, updatedAtMillis: Long) = Unit
        override suspend fun deleteDocument(id: Long) = Unit
        override suspend fun verifyFileAvailability(): Int = 0
    }
}

