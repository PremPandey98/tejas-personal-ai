package com.prem.tejas.data.repository

import com.prem.tejas.data.local.dao.KnowledgeSearchDao
import com.prem.tejas.data.local.dao.OcrSearchMatchRow
import com.prem.tejas.data.local.entity.DocumentEntity
import com.prem.tejas.data.local.entity.NoteEntity
import com.prem.tejas.domain.model.DocumentCategory
import com.prem.tejas.domain.model.KnowledgeSearchFilter
import com.prem.tejas.domain.model.KnowledgeSearchResult
import com.prem.tejas.domain.model.KnowledgeSearchSource
import com.prem.tejas.domain.model.NoteCategory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class KnowledgeSearchRepositoryImplTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Test
    fun `search combines notes documents and ocr pages with deduplication and ranking`() = runTest {
        val fakeDao = FakeKnowledgeSearchDao(
            notes = listOf(
                NoteEntity(
                    id = 1L,
                    title = "Invoice Checklist",
                    content = "Verify invoice totals and tax ID",
                    category = NoteCategory.WORK,
                    tags = "invoice\u001Ffinance",
                    isPinned = true,
                    isArchived = false,
                    isTrashed = false,
                    trashedAtMillis = null,
                    createdAtMillis = 100L,
                    updatedAtMillis = 300L
                )
            ),
            documents = listOf(
                DocumentEntity(
                    id = 2L,
                    title = "January Invoice Scan",
                    originalFileName = "jan_invoice.pdf",
                    mimeType = "application/pdf",
                    fileExtension = "pdf",
                    category = DocumentCategory.FINANCE,
                    fileSizeBytes = 2048L,
                    sha256Hash = "abc",
                    localFilePath = "/tmp/jan_invoice.pdf",
                    sourceDisplayName = "jan_invoice.pdf",
                    importedAtMillis = 100L,
                    updatedAtMillis = 250L,
                    isFileMissing = false
                )
            ),
            ocrPages = listOf(
                OcrSearchMatchRow(
                    ocrPageId = 10L,
                    documentId = 2L,
                    documentTitle = "January Invoice Scan",
                    category = DocumentCategory.FINANCE,
                    isFileMissing = false,
                    pageNumber = 2,
                    recognizedText = "Total invoice amount due is 4500 INR.",
                    processedAtMillis = 260L
                )
            )
        )

        val repo = KnowledgeSearchRepositoryImpl(fakeDao, testDispatcher)
        val response = repo.search("invoice", KnowledgeSearchFilter.ALL)

        assertEquals(3, response.totalCount)
        assertEquals(1, response.countBySource[KnowledgeSearchSource.NOTE])
        assertEquals(1, response.countBySource[KnowledgeSearchSource.DOCUMENT])
        assertEquals(1, response.countBySource[KnowledgeSearchSource.OCR_PAGE])
        assertTrue(response.results.first() is KnowledgeSearchResult.NoteResult)
        val ocrResult = response.results.filterIsInstance<KnowledgeSearchResult.OcrPageResult>().single()
        assertEquals(2, ocrResult.pageNumber)
    }

    @Test
    fun `search enforces quoted phrase on OCR pages and respects source filter`() = runTest {
        val fakeDao = FakeKnowledgeSearchDao(
            ocrPages = listOf(
                OcrSearchMatchRow(
                    ocrPageId = 1L,
                    documentId = 5L,
                    documentTitle = "Bank Statement",
                    category = DocumentCategory.FINANCE,
                    isFileMissing = false,
                    pageNumber = 1,
                    recognizedText = "Opening balance carried forward",
                    processedAtMillis = 100L
                ),
                OcrSearchMatchRow(
                    ocrPageId = 2L,
                    documentId = 5L,
                    documentTitle = "Bank Statement",
                    category = DocumentCategory.FINANCE,
                    isFileMissing = false,
                    pageNumber = 2,
                    recognizedText = "Balance check for opening account",
                    processedAtMillis = 100L
                )
            )
        )

        val repo = KnowledgeSearchRepositoryImpl(fakeDao, testDispatcher)
        val response = repo.search("\"opening balance\"", KnowledgeSearchFilter.OCR_PAGES)

        assertEquals(1, response.totalCount)
        val match = response.results.single() as KnowledgeSearchResult.OcrPageResult
        assertEquals(1, match.pageNumber)
    }

    @Test
    fun `blank or punctuation-only query returns empty without failing`() = runTest {
        val repo = KnowledgeSearchRepositoryImpl(FakeKnowledgeSearchDao(), testDispatcher)
        val response = repo.search("  ***   ")
        assertEquals(0, response.totalCount)
        assertTrue(response.results.isEmpty())
    }

    @Test
    fun `observeOverview combines live local counts`() = runTest {
        val repo = KnowledgeSearchRepositoryImpl(
            FakeKnowledgeSearchDao(),
            UnconfinedTestDispatcher(testScheduler)
        )
        val overview = repo.observeOverview().first()
        assertEquals(2, overview.activeNoteCount)
        assertEquals(3, overview.documentCount)
        assertEquals(5, overview.ocrIndexedPageCount)
        assertEquals(1, overview.ocrCompletedDocumentCount)
    }

    private class FakeKnowledgeSearchDao(
        private val notes: List<NoteEntity> = emptyList(),
        private val documents: List<DocumentEntity> = emptyList(),
        private val ocrPages: List<OcrSearchMatchRow> = emptyList()
    ) : KnowledgeSearchDao {

        override suspend fun searchActiveNotesFts(ftsQuery: String, limit: Int): List<NoteEntity> {
            val tokens = ftsQuery.split(" ").map { it.removeSuffix("*").lowercase() }
            return notes.filter { note ->
                val text = "${note.title} ${note.content}".lowercase()
                tokens.all { text.contains(it) }
            }
        }

        override suspend fun searchActiveNotesByTagOrCategory(
            likePattern: String,
            limit: Int
        ): List<NoteEntity> {
            val needle = likePattern.trim('%').lowercase()
            return notes.filter {
                it.tags.lowercase().contains(needle) || it.category.displayName.lowercase().contains(needle)
            }
        }

        override suspend fun searchDocumentsMetadata(
            likePattern: String,
            limit: Int
        ): List<DocumentEntity> {
            val needle = likePattern.trim('%').lowercase()
            return documents.filter {
                it.title.lowercase().contains(needle) ||
                    it.originalFileName.lowercase().contains(needle) ||
                    it.category.label.lowercase().contains(needle) ||
                    it.fileExtension.lowercase().contains(needle)
            }
        }

        override suspend fun searchOcrPagesFts(
            ftsQuery: String,
            limit: Int
        ): List<OcrSearchMatchRow> {
            val tokens = ftsQuery.split(" ").map { it.removeSuffix("*").lowercase() }
            return ocrPages.filter { row ->
                val text = row.recognizedText.lowercase()
                tokens.all { text.contains(it) }
            }
        }

        override fun observeActiveNoteCount(): Flow<Int> = MutableStateFlow(2)
        override fun observeDocumentCount(): Flow<Int> = MutableStateFlow(3)
        override fun observeOcrIndexedPageCount(): Flow<Int> = MutableStateFlow(5)
        override fun observeOcrCompletedDocumentCount(): Flow<Int> = MutableStateFlow(1)
    }
}

