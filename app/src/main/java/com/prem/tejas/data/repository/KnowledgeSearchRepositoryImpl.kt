package com.prem.tejas.data.repository

import com.prem.tejas.data.local.dao.KnowledgeSearchDao
import com.prem.tejas.data.mapper.NoteMapper
import com.prem.tejas.data.search.KnowledgeSearchQueryHelper
import com.prem.tejas.core.common.IoDispatcher
import com.prem.tejas.domain.model.KnowledgeSearchFilter
import com.prem.tejas.domain.model.KnowledgeSearchOverview
import com.prem.tejas.domain.model.KnowledgeSearchResponse
import com.prem.tejas.domain.model.KnowledgeSearchResult
import com.prem.tejas.domain.model.KnowledgeSearchSource
import com.prem.tejas.domain.repository.KnowledgeSearchRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

@Singleton
class KnowledgeSearchRepositoryImpl @Inject constructor(
    private val searchDao: KnowledgeSearchDao,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : KnowledgeSearchRepository {

    override suspend fun search(
        query: String,
        sourceFilter: KnowledgeSearchFilter
    ): KnowledgeSearchResponse = withContext(ioDispatcher) {
        val normalizedQuery = KnowledgeSearchQueryHelper.normalizeQuery(query)
        val ftsQuery = KnowledgeSearchQueryHelper.buildFtsQuery(normalizedQuery)
        val likePattern = KnowledgeSearchQueryHelper.buildLikePattern(normalizedQuery)
        if (ftsQuery == null && likePattern == null) {
            return@withContext KnowledgeSearchResponse(
                query = normalizedQuery,
                results = emptyList(),
                totalCount = 0,
                countBySource = emptyMap()
            )
        }

        val rawResults = ArrayList<KnowledgeSearchResult>()

        if (sourceFilter == KnowledgeSearchFilter.ALL || sourceFilter == KnowledgeSearchFilter.NOTES) {
            val ftsNotes = if (ftsQuery != null) searchDao.searchActiveNotesFts(ftsQuery) else emptyList()
            val tagOrCategoryNotes = if (likePattern != null) {
                searchDao.searchActiveNotesByTagOrCategory(likePattern)
            } else {
                emptyList()
            }
            val combinedNotes = (ftsNotes + tagOrCategoryNotes).distinctBy { it.id }
            for (entity in combinedNotes) {
                val note = NoteMapper.toDomain(entity)
                val snippetSource = note.content.ifBlank {
                    if (note.tags.isNotEmpty()) note.tags.joinToString(", ") { "#$it" } else note.category.displayName
                }
                rawResults.add(
                    KnowledgeSearchResult.NoteResult(
                        noteId = note.id,
                        title = note.title.ifBlank { "Untitled Note" },
                        category = note.category,
                        tags = note.tags,
                        isPinned = note.isPinned,
                        snippet = KnowledgeSearchQueryHelper.extractSnippet(snippetSource, normalizedQuery),
                        updatedAtMillis = note.updatedAtMillis,
                        relevanceScore = KnowledgeSearchQueryHelper.scoreNote(
                            title = note.title,
                            content = note.content,
                            tags = note.tags,
                            categoryLabel = note.category.displayName,
                            isPinned = note.isPinned,
                            rawQuery = normalizedQuery
                        )
                    )
                )
            }
        }

        if (sourceFilter == KnowledgeSearchFilter.ALL || sourceFilter == KnowledgeSearchFilter.DOCUMENTS) {
            val tokenLikes = KnowledgeSearchQueryHelper.extractTokens(normalizedQuery)
            val docCandidates = if (likePattern != null) {
                val primary = searchDao.searchDocumentsMetadata(likePattern)
                if (primary.isNotEmpty() || tokenLikes.size <= 1) {
                    primary
                } else {
                    tokenLikes.flatMap { token ->
                        KnowledgeSearchQueryHelper.buildLikePattern(token)
                            ?.let { searchDao.searchDocumentsMetadata(it) }
                            ?: emptyList()
                    }.distinctBy { it.id }.filter { doc ->
                        val haystack = buildString {
                            append(doc.title).append(' ')
                            append(doc.originalFileName).append(' ')
                            append(doc.sourceDisplayName.orEmpty()).append(' ')
                            append(doc.category.label).append(' ')
                            append(doc.fileExtension)
                        }.lowercase()
                        tokenLikes.all { haystack.contains(it) }
                    }
                }
            } else {
                emptyList()
            }

            for (doc in docCandidates) {
                val isPdf = doc.fileExtension.equals("pdf", ignoreCase = true) ||
                    doc.mimeType.equals("application/pdf", ignoreCase = true)
                val snippetText = buildString {
                    append(doc.originalFileName)
                    if (!doc.sourceDisplayName.isNullOrBlank() && doc.sourceDisplayName != doc.originalFileName) {
                        append(" • ")
                        append(doc.sourceDisplayName)
                    }
                }
                rawResults.add(
                    KnowledgeSearchResult.DocumentResult(
                        documentId = doc.id,
                        title = doc.title,
                        originalFileName = doc.originalFileName,
                        category = doc.category,
                        fileExtension = doc.fileExtension,
                        isPdf = isPdf,
                        isFileMissing = doc.isFileMissing,
                        snippet = KnowledgeSearchQueryHelper.extractSnippet(snippetText, normalizedQuery),
                        updatedAtMillis = doc.updatedAtMillis,
                        relevanceScore = KnowledgeSearchQueryHelper.scoreDocument(
                            title = doc.title,
                            originalFileName = doc.originalFileName,
                            sourceDisplayName = doc.sourceDisplayName,
                            categoryLabel = doc.category.label,
                            fileExtension = doc.fileExtension,
                            rawQuery = normalizedQuery
                        )
                    )
                )
            }
        }

        if (sourceFilter == KnowledgeSearchFilter.ALL || sourceFilter == KnowledgeSearchFilter.OCR_PAGES) {
            val ocrMatches = if (ftsQuery != null) searchDao.searchOcrPagesFts(ftsQuery) else emptyList()
            val isQuotedPhrase = KnowledgeSearchQueryHelper.isQuotedPhraseQuery(normalizedQuery)
            val phraseTerm = KnowledgeSearchQueryHelper.extractPhraseTerm(normalizedQuery).lowercase()

            for (row in ocrMatches) {
                if (isQuotedPhrase && phraseTerm.isNotBlank() &&
                    !row.recognizedText.lowercase().contains(phraseTerm)
                ) {
                    continue
                }
                rawResults.add(
                    KnowledgeSearchResult.OcrPageResult(
                        ocrPageId = row.ocrPageId,
                        documentId = row.documentId,
                        documentTitle = row.documentTitle,
                        pageNumber = row.pageNumber,
                        category = row.category,
                        isFileMissing = row.isFileMissing,
                        snippet = KnowledgeSearchQueryHelper.extractSnippet(
                            text = row.recognizedText,
                            rawQuery = normalizedQuery
                        ),
                        updatedAtMillis = row.processedAtMillis,
                        relevanceScore = KnowledgeSearchQueryHelper.scoreOcrPage(
                            recognizedText = row.recognizedText,
                            documentTitle = row.documentTitle,
                            rawQuery = normalizedQuery
                        )
                    )
                )
            }
        }

        val ranked = KnowledgeSearchQueryHelper.deduplicateAndRank(rawResults)
        val counts = ranked.groupingBy { it.source }.eachCount()

        KnowledgeSearchResponse(
            query = normalizedQuery,
            results = ranked,
            totalCount = ranked.size,
            countBySource = mapOf(
                KnowledgeSearchSource.NOTE to (counts[KnowledgeSearchSource.NOTE] ?: 0),
                KnowledgeSearchSource.DOCUMENT to (counts[KnowledgeSearchSource.DOCUMENT] ?: 0),
                KnowledgeSearchSource.OCR_PAGE to (counts[KnowledgeSearchSource.OCR_PAGE] ?: 0)
            )
        )
    }

    override fun observeOverview(): Flow<KnowledgeSearchOverview> = combine(
        searchDao.observeActiveNoteCount(),
        searchDao.observeDocumentCount(),
        searchDao.observeOcrIndexedPageCount(),
        searchDao.observeOcrCompletedDocumentCount()
    ) { noteCount, docCount, ocrPageCount, ocrDocCount ->
        KnowledgeSearchOverview(
            activeNoteCount = noteCount,
            documentCount = docCount,
            ocrIndexedPageCount = ocrPageCount,
            ocrCompletedDocumentCount = ocrDocCount
        )
    }.flowOn(ioDispatcher)
}

