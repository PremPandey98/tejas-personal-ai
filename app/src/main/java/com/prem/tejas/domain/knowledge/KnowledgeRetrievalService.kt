package com.prem.tejas.domain.knowledge

import com.prem.tejas.core.common.IoDispatcher
import com.prem.tejas.data.local.dao.KnowledgeSearchDao
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline-first, FTS4-backed local knowledge retrieval service for Phase 5.6 RAG.
 *
 * Guarantees:
 * - Reuses existing SQLite FTS4 tables (`notes_fts`, `document_ocr_pages_fts`) via
 *   [KnowledgeSearchDao] with zero schema changes and zero embeddings.
 * - Never fabricates document content from metadata-only `DocumentEntity` rows.
 * - Preserves accurate PDF/OCR page numbers and stable source references.
 * - Enforces chunk count (`<= 3` default) and token budget (`<= 280` default).
 * - Propagates [CancellationException] and returns typed [KnowledgeRetrievalResult.FAILED]
 *   on unexpected errors so normal chat never breaks.
 */
@Singleton
class KnowledgeRetrievalService @Inject constructor(
    private val searchDao: KnowledgeSearchDao,
    private val queryNormalizer: KnowledgeQueryNormalizer,
    private val chunkSelector: KnowledgeChunkSelector,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher
) {

    suspend fun retrieve(
        request: KnowledgeRetrievalRequest,
        isEnabled: Boolean = true
    ): KnowledgeRetrievalResult = withContext(ioDispatcher) {
        if (!isEnabled) {
            return@withContext KnowledgeRetrievalResult.DISABLED
        }

        val normalized = queryNormalizer.normalize(request.originalQuery)
        val primaryFts = normalized.primaryFtsQuery
            ?: return@withContext KnowledgeRetrievalResult.INVALID_QUERY

        try {
            val primaryCandidates = fetchCandidates(primaryFts)
            val candidates = if (primaryCandidates.isEmpty() && normalized.fallbackOrFtsQuery != null) {
                fetchCandidates(normalized.fallbackOrFtsQuery)
            } else {
                primaryCandidates
            }

            if (candidates.isEmpty()) {
                return@withContext KnowledgeRetrievalResult.EMPTY
            }

            val selected = chunkSelector.selectTopChunks(
                candidates = candidates,
                meaningfulTokens = normalized.meaningfulTokens,
                maxChunks = request.maxChunks,
                maxTokenBudget = request.maxTokenBudget
            )

            if (selected.chunks.isEmpty()) {
                KnowledgeRetrievalResult.EMPTY
            } else {
                KnowledgeRetrievalResult(
                    status = KnowledgeRetrievalStatus.SUCCESS,
                    chunks = selected.chunks,
                    totalEstimatedTokens = selected.totalEstimatedTokens,
                    citations = selected.chunks.map { it.toCitation() }
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            KnowledgeRetrievalResult.failed()
        }
    }

    private suspend fun fetchCandidates(ftsQuery: String): List<RawKnowledgeSourceCandidate> {
        val candidates = ArrayList<RawKnowledgeSourceCandidate>()

        // 1. Active Notes (DAO already excludes trashed and archived notes).
        val notes = searchDao.searchActiveNotesFts(ftsQuery, NOTE_FETCH_LIMIT)
        for (note in notes) {
            if (note.id <= 0L) continue
            val content = note.content.trim()
            if (content.isEmpty()) continue
            candidates.add(
                RawKnowledgeSourceCandidate(
                    sourceType = KnowledgeSourceType.NOTE,
                    title = note.title.trim().ifEmpty { "Untitled Note" },
                    fullText = content,
                    pageNumber = null,
                    stableSourceRef = "note:${note.id}",
                    baseScore = if (note.isPinned) 14.0 else 10.0,
                    updatedAtMillis = note.updatedAtMillis
                )
            )
        }

        // 2. OCR-indexed document pages (preserves accurate page references; never fabricates PDF text).
        val ocrPages = searchDao.searchOcrPagesFts(ftsQuery, OCR_FETCH_LIMIT)
        for (page in ocrPages) {
            if (page.documentId <= 0L || page.ocrPageId <= 0L || page.pageNumber < 1) continue
            val text = page.recognizedText.trim()
            if (text.isEmpty()) continue
            candidates.add(
                RawKnowledgeSourceCandidate(
                    sourceType = KnowledgeSourceType.OCR_PAGE,
                    title = page.documentTitle.trim().ifEmpty { "Scanned Document" },
                    fullText = text,
                    pageNumber = page.pageNumber,
                    stableSourceRef = "ocr:${page.documentId}:p${page.pageNumber}",
                    baseScore = 9.0,
                    updatedAtMillis = page.processedAtMillis
                )
            )
        }

        return candidates
    }

    companion object {
        private const val NOTE_FETCH_LIMIT = 15
        private const val OCR_FETCH_LIMIT = 20
    }
}

