package com.prem.tejas.domain.knowledge

import com.prem.tejas.data.local.dao.KnowledgeSearchDao
import com.prem.tejas.data.local.dao.OcrSearchMatchRow
import com.prem.tejas.data.local.entity.DocumentEntity
import com.prem.tejas.data.local.entity.NoteEntity
import com.prem.tejas.domain.model.DocumentCategory
import com.prem.tejas.domain.model.NoteCategory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class KnowledgeRetrievalServiceTest {

    private val testDispatcher = StandardTestDispatcher()

    private class FakeKnowledgeSearchDao : KnowledgeSearchDao {
        var notesByQuery: (String) -> List<NoteEntity> = { emptyList() }
        var ocrByQuery: (String) -> List<OcrSearchMatchRow> = { emptyList() }
        var exceptionToThrow: Throwable? = null
        val executedFtsQueries = mutableListOf<String>()

        override suspend fun searchActiveNotesFts(ftsQuery: String, limit: Int): List<NoteEntity> {
            exceptionToThrow?.let { throw it }
            executedFtsQueries.add("notes:$ftsQuery")
            return notesByQuery(ftsQuery)
        }

        override suspend fun searchActiveNotesByTagOrCategory(likePattern: String, limit: Int): List<NoteEntity> =
            emptyList()

        override suspend fun searchDocumentsMetadata(likePattern: String, limit: Int): List<DocumentEntity> =
            emptyList()

        override suspend fun searchOcrPagesFts(ftsQuery: String, limit: Int): List<OcrSearchMatchRow> {
            exceptionToThrow?.let { throw it }
            executedFtsQueries.add("ocr:$ftsQuery")
            return ocrByQuery(ftsQuery)
        }

        override fun observeActiveNoteCount(): Flow<Int> = MutableStateFlow(0)
        override fun observeDocumentCount(): Flow<Int> = MutableStateFlow(0)
        override fun observeOcrIndexedPageCount(): Flow<Int> = MutableStateFlow(0)
        override fun observeOcrCompletedDocumentCount(): Flow<Int> = MutableStateFlow(0)
    }

    private fun note(id: Long, title: String, content: String, pinned: Boolean = false) = NoteEntity(
        id = id,
        title = title,
        content = content,
        category = NoteCategory.WORK,
        tags = "android",
        isPinned = pinned,
        isArchived = false,
        isTrashed = false,
        trashedAtMillis = null,
        createdAtMillis = 1_000L,
        updatedAtMillis = 2_000L + id
    )

    private fun ocr(pageId: Long, docId: Long, title: String, page: Int, text: String) = OcrSearchMatchRow(
        ocrPageId = pageId,
        documentId = docId,
        documentTitle = title,
        category = DocumentCategory.OTHER,
        isFileMissing = false,
        pageNumber = page,
        recognizedText = text,
        processedAtMillis = 3_000L + pageId
    )

    @Test
    fun retrievesCombinedNotesAndOcrPagesWithCitationsAndStableRefs() = runTest(testDispatcher) {
        val dao = FakeKnowledgeSearchDao().apply {
            notesByQuery = { listOf(note(1L, "Android Plan", "Use Kotlin coroutines and Room FTS4.")) }
            ocrByQuery = { listOf(ocr(10L, 5L, "Resume PDF", 2, "Experience with Kotlin Android apps.")) }
        }
        val service = KnowledgeRetrievalService(
            searchDao = dao,
            queryNormalizer = KnowledgeQueryNormalizer(),
            chunkSelector = KnowledgeChunkSelector(),
            ioDispatcher = testDispatcher
        )

        val result = service.retrieve(
            KnowledgeRetrievalRequest("Find my Kotlin Android notes", "kotlin android")
        )
        assertEquals(KnowledgeRetrievalStatus.SUCCESS, result.status)
        assertEquals(2, result.chunks.size)
        assertEquals(2, result.citations.size)
        assertTrue(result.chunks.any { it.stableSourceRef == "note:1" && it.pageNumber == null })
        assertTrue(result.chunks.any { it.stableSourceRef == "ocr:5:p2" && it.pageNumber == 2 })
        assertTrue(result.totalEstimatedTokens <= KnowledgeRetrievalRequest.DEFAULT_MAX_TOKEN_BUDGET)
    }

    @Test
    fun usesControlledOrFallbackWhenPrimaryAndQueryReturnsEmpty() = runTest(testDispatcher) {
        val dao = FakeKnowledgeSearchDao().apply {
            notesByQuery = { q ->
                if (q.contains(" OR ")) listOf(note(2L, "Kotlin Guide", "Kotlin architecture basics."))
                else emptyList()
            }
        }
        val service = KnowledgeRetrievalService(
            searchDao = dao,
            queryNormalizer = KnowledgeQueryNormalizer(),
            chunkSelector = KnowledgeChunkSelector(),
            ioDispatcher = testDispatcher
        )

        val result = service.retrieve(
            KnowledgeRetrievalRequest("Kotlin quantum migration", "kotlin quantum migration")
        )
        assertEquals(KnowledgeRetrievalStatus.SUCCESS, result.status)
        assertTrue(dao.executedFtsQueries.any { it.contains(" OR ") })
        assertEquals(1, result.chunks.size)
    }

    @Test
    fun handlesDisabledInvalidQueryEmptyFailureAndCancellation() = runTest(testDispatcher) {
        val dao = FakeKnowledgeSearchDao()
        val service = KnowledgeRetrievalService(
            searchDao = dao,
            queryNormalizer = KnowledgeQueryNormalizer(),
            chunkSelector = KnowledgeChunkSelector(),
            ioDispatcher = testDispatcher
        )

        assertEquals(
            KnowledgeRetrievalStatus.DISABLED,
            service.retrieve(KnowledgeRetrievalRequest("kotlin", "kotlin"), isEnabled = false).status
        )
        assertEquals(
            KnowledgeRetrievalStatus.INVALID_QUERY,
            service.retrieve(KnowledgeRetrievalRequest("   ", "")).status
        )
        assertEquals(
            KnowledgeRetrievalStatus.INVALID_QUERY,
            service.retrieve(KnowledgeRetrievalRequest("what is the for my", "")).status
        )
        assertEquals(
            KnowledgeRetrievalStatus.EMPTY,
            service.retrieve(KnowledgeRetrievalRequest("kotlin", "kotlin")).status
        )

        dao.exceptionToThrow = IllegalStateException("SQLite error")
        assertEquals(
            KnowledgeRetrievalStatus.FAILED,
            service.retrieve(KnowledgeRetrievalRequest("kotlin", "kotlin")).status
        )

        dao.exceptionToThrow = CancellationException("cancelled")
        var caught = false
        try {
            service.retrieve(KnowledgeRetrievalRequest("kotlin", "kotlin"))
        } catch (_: CancellationException) {
            caught = true
        }
        assertTrue(caught)
    }
}

