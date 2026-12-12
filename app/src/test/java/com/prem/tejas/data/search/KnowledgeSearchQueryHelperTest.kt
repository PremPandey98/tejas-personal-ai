package com.prem.tejas.data.search

import com.prem.tejas.domain.model.DocumentCategory
import com.prem.tejas.domain.model.KnowledgeSearchResult
import com.prem.tejas.domain.model.NoteCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KnowledgeSearchQueryHelperTest {

    @Test
    fun `buildFtsQuery sanitizes punctuation and lowercases FTS boolean words`() {
        assertNull(KnowledgeSearchQueryHelper.buildFtsQuery("   "))
        assertNull(KnowledgeSearchQueryHelper.buildFtsQuery("!!! --- \"\""))
        assertEquals(
            "kotlin* and* room*",
            KnowledgeSearchQueryHelper.buildFtsQuery("Kotlin AND Room!")
        )
        assertEquals(
            "monthly* balance*",
            KnowledgeSearchQueryHelper.buildFtsQuery("\"Monthly Balance\"")
        )
    }

    @Test
    fun `buildLikePattern escapes SQL wildcards safely`() {
        assertEquals("%100\\%\\_report\\\\%", KnowledgeSearchQueryHelper.buildLikePattern("100%_report\\"))
        assertNull(KnowledgeSearchQueryHelper.buildLikePattern("   "))
    }

    @Test
    fun `extractSnippet centers window around matched keyword`() {
        val text = "This is a very long scanned invoice paragraph explaining the quarterly architecture " +
            "and monthly statement balance reconciliation for account 5151 in January."
        val snippet = KnowledgeSearchQueryHelper.extractSnippet(text, "reconciliation", maxLength = 70)
        assertTrue(snippet.contains("reconciliation"))
        assertTrue(snippet.length <= 74)
    }

    @Test
    fun `deduplicateAndRank prefers higher relevance and removes duplicate keys`() {
        val lowNote = KnowledgeSearchResult.NoteResult(
            noteId = 1L,
            title = "General",
            category = NoteCategory.PERSONAL,
            tags = emptyList(),
            isPinned = false,
            snippet = "budget",
            updatedAtMillis = 100L,
            relevanceScore = 40
        )
        val highNote = lowNote.copy(relevanceScore = 150)
        val ocrMatch = KnowledgeSearchResult.OcrPageResult(
            ocrPageId = 10L,
            documentId = 2L,
            documentTitle = "Statement",
            pageNumber = 3,
            category = DocumentCategory.FINANCE,
            isFileMissing = false,
            snippet = "budget line",
            updatedAtMillis = 200L,
            relevanceScore = 90
        )

        val ranked = KnowledgeSearchQueryHelper.deduplicateAndRank(listOf(lowNote, ocrMatch, highNote))
        assertEquals(2, ranked.size)
        assertEquals("note_1", ranked[0].stableKey)
        assertEquals(150, ranked[0].relevanceScore)
        assertEquals("ocr_2_3", ranked[1].stableKey)
    }
}

