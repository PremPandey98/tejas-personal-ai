package com.prem.tejas.ui.screens.documents

import android.net.Uri
import com.prem.tejas.domain.model.Document
import com.prem.tejas.domain.model.DocumentCategory
import com.prem.tejas.domain.model.DocumentImportOutcome
import com.prem.tejas.domain.model.DocumentImportProgress
import com.prem.tejas.domain.model.DocumentSortOption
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DocumentsViewModelTest {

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
    fun `search category filter and sort options work deterministically`() = runTest {
        val docs = listOf(
            sampleDoc(id = 1L, title = "Zebra Contract", category = DocumentCategory.WORK, size = 1000L, importedAt = 200L),
            sampleDoc(id = 2L, title = "Alpha Receipt", category = DocumentCategory.FINANCE, size = 5000L, importedAt = 100L)
        )
        val repository = FakeDocumentRepository(docs)
        val viewModel = DocumentsViewModel(repository)
        val collector = backgroundScope.launch(testDispatcher) { viewModel.uiState.collect() }
        advanceUntilIdle()

        // Default IMPORTED_DESC
        assertEquals(listOf("Zebra Contract", "Alpha Receipt"), viewModel.uiState.value.documents.map { it.title })

        // Sort by NAME_ASC
        viewModel.onSortOptionSelected(DocumentSortOption.NAME_ASC)
        advanceUntilIdle()
        assertEquals(listOf("Alpha Receipt", "Zebra Contract"), viewModel.uiState.value.documents.map { it.title })

        // Sort by SIZE_DESC
        viewModel.onSortOptionSelected(DocumentSortOption.SIZE_DESC)
        advanceUntilIdle()
        assertEquals(listOf("Alpha Receipt", "Zebra Contract"), viewModel.uiState.value.documents.map { it.title })

        // Category filter
        viewModel.onCategorySelected(DocumentCategory.WORK)
        advanceUntilIdle()
        assertEquals(listOf("Zebra Contract"), viewModel.uiState.value.documents.map { it.title })

        // Clear category and search
        viewModel.onCategorySelected(DocumentCategory.WORK)
        viewModel.onSearchQueryChanged("Receipt")
        advanceUntilIdle()
        assertEquals(listOf("Alpha Receipt"), viewModel.uiState.value.documents.map { it.title })

        collector.cancel()
    }

    @Test
    fun `rename category update and delete update state safely`() = runTest {
        val doc = sampleDoc(id = 10L, title = "Old Title", category = DocumentCategory.OTHER, size = 2048L, importedAt = 500L)
        val repository = FakeDocumentRepository(listOf(doc))
        val viewModel = DocumentsViewModel(repository)
        val collector = backgroundScope.launch(testDispatcher) { viewModel.uiState.collect() }
        advanceUntilIdle()

        // Empty rename shows validation error
        viewModel.requestRename(doc)
        viewModel.onRenameInputChanged("   ")
        viewModel.confirmRename()
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.renameError)

        // Valid rename updates title
        viewModel.onRenameInputChanged("New Title")
        viewModel.confirmRename()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.renameTarget)
        assertEquals("New Title", viewModel.uiState.value.documents.first().title)

        // Category update
        viewModel.onUpdateCategory(viewModel.uiState.value.documents.first(), DocumentCategory.IDENTITY)
        advanceUntilIdle()
        assertEquals(DocumentCategory.IDENTITY, viewModel.uiState.value.documents.first().category)

        // Delete confirmation
        val updated = viewModel.uiState.value.documents.first()
        viewModel.requestDelete(updated)
        assertNotNull(viewModel.uiState.value.deleteTarget)
        viewModel.confirmDelete()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.deleteTarget)
        assertTrue(viewModel.uiState.value.documents.isEmpty())

        collector.cancel()
    }

    @Test
    fun `duplicate and unsupported import outcomes surface clear prompts`() = runTest {
        val existing = sampleDoc(id = 1L, title = "Existing PDF", category = DocumentCategory.PERSONAL, size = 300L, importedAt = 100L)
        val repository = FakeDocumentRepository(listOf(existing)).apply {
            nextImportOutcomes = listOf(
                DocumentImportOutcome.Duplicate(existing, "copy.pdf")
            )
        }
        val viewModel = DocumentsViewModel(repository)
        val collector = backgroundScope.launch(testDispatcher) { viewModel.uiState.collect() }
        advanceUntilIdle()

        viewModel.onImportUrisSelected(listOf(Uri.EMPTY))
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.duplicatePrompt)
        viewModel.dismissDuplicatePrompt()
        assertNull(viewModel.uiState.value.duplicatePrompt)

        repository.nextImportOutcomes = listOf(
            DocumentImportOutcome.UnsupportedFormat("bad.zip", "zip")
        )
        viewModel.onImportUrisSelected(listOf(Uri.EMPTY))
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.errorMessage?.contains("Unsupported format") == true)
        viewModel.dismissError()
        assertNull(viewModel.uiState.value.errorMessage)

        collector.cancel()
    }

    private fun sampleDoc(
        id: Long,
        title: String,
        category: DocumentCategory,
        size: Long,
        importedAt: Long
    ) = Document(
        id = id,
        title = title,
        originalFileName = "$title.pdf",
        mimeType = "application/pdf",
        fileExtension = "pdf",
        category = category,
        fileSizeBytes = size,
        sha256Hash = id.toString().padStart(64, '0'),
        localFilePath = "/tmp/$id.pdf",
        sourceDisplayName = "$title.pdf",
        importedAtMillis = importedAt,
        updatedAtMillis = importedAt,
        isFileMissing = false
    )

    private class FakeDocumentRepository(
        initialDocs: List<Document> = emptyList()
    ) : DocumentRepository {
        private val docsFlow = MutableStateFlow(initialDocs)
        var nextImportOutcomes: List<DocumentImportOutcome> = emptyList()

        override fun observeDocuments(): Flow<List<Document>> = docsFlow

        override suspend fun getDocumentById(id: Long): Document? =
            docsFlow.value.firstOrNull { it.id == id }

        override suspend fun findBySha256(sha256Hash: String): Document? =
            docsFlow.value.firstOrNull { it.sha256Hash == sha256Hash }

        override suspend fun importDocuments(
            uris: List<Uri>,
            defaultCategory: DocumentCategory,
            onProgress: (DocumentImportProgress) -> Unit
        ): List<DocumentImportOutcome> = nextImportOutcomes

        override suspend fun renameDocument(id: Long, newTitle: String, updatedAtMillis: Long) {
            docsFlow.value = docsFlow.value.map {
                if (it.id == id) it.copy(title = newTitle, updatedAtMillis = updatedAtMillis) else it
            }
        }

        override suspend fun updateCategory(id: Long, category: DocumentCategory, updatedAtMillis: Long) {
            docsFlow.value = docsFlow.value.map {
                if (it.id == id) it.copy(category = category, updatedAtMillis = updatedAtMillis) else it
            }
        }

        override suspend fun deleteDocument(id: Long) {
            docsFlow.value = docsFlow.value.filterNot { it.id == id }
        }

        override suspend fun verifyFileAvailability(): Int =
            docsFlow.value.count { it.isFileMissing }
    }
}

