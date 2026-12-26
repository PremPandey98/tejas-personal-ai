package com.prem.tejas.domain.knowledge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KnowledgeChunkSelectorTest {

    private val selector = KnowledgeChunkSelector()

    @Test
    fun selectsCoherentWindowAroundMatchedTermsNearEndOfLongText() {
        val longText = buildString {
            append("Unrelated intro paragraph about grocery shopping and weekend errands. ")
            append((1..12).joinToString(" ") { "Filler sentence number $it about daily routines." })
            append("\n\nThe Android RAG architecture uses SQLite FTS4 indexes and strict token budgets for offline answers.")
        }
        val excerpt = selector.selectExcerpt(longText, listOf("sqlite", "fts4", "rag"))
        assertTrue(excerpt != null)
        assertTrue(excerpt!!.contains("SQLite FTS4"))
        assertTrue(excerpt.length <= KnowledgeChunkSelector.TARGET_EXCERPT_MAX_CHARS)
    }

    @Test
    fun handlesEmptyContentUnicodeAndHinglish() {
        assertNull(selector.selectExcerpt("   \n\t ", listOf("android")))
        val hinglish = "Mera Kotlin project offline chalega aur SQLite FTS4 use karega."
        val excerpt = selector.selectExcerpt(hinglish, listOf("kotlin", "fts4"))
        assertEquals(hinglish, excerpt)
    }

    @Test
    fun deduplicatesOverlappingExcerptsAndEnforcesSourceDiversity() {
        val candidates = listOf(
            RawKnowledgeSourceCandidate(
                sourceType = KnowledgeSourceType.OCR_PAGE,
                title = "Guide",
                fullText = "Kotlin coroutines enable structured concurrency in Android apps.",
                pageNumber = 1,
                stableSourceRef = "ocr:10:p1",
                baseScore = 10.0,
                updatedAtMillis = 100L
            ),
            RawKnowledgeSourceCandidate(
                sourceType = KnowledgeSourceType.OCR_PAGE,
                title = "Guide",
                fullText = "Kotlin coroutines enable structured concurrency in Android apps.",
                pageNumber = 2,
                stableSourceRef = "ocr:10:p2",
                baseScore = 9.5,
                updatedAtMillis = 100L
            ),
            RawKnowledgeSourceCandidate(
                sourceType = KnowledgeSourceType.OCR_PAGE,
                title = "Guide",
                fullText = "Flow streams emit asynchronous Kotlin data values safely over time.",
                pageNumber = 3,
                stableSourceRef = "ocr:10:p3",
                baseScore = 9.0,
                updatedAtMillis = 100L
            ),
            RawKnowledgeSourceCandidate(
                sourceType = KnowledgeSourceType.NOTE,
                title = "Kotlin Note",
                fullText = "Use ViewModel with StateFlow for Kotlin UI state management.",
                pageNumber = null,
                stableSourceRef = "note:5",
                baseScore = 8.5,
                updatedAtMillis = 200L
            )
        )

        val result = selector.selectTopChunks(
            candidates = candidates,
            meaningfulTokens = listOf("kotlin"),
            maxChunks = 3,
            maxTokenBudget = 280
        )
        assertEquals(3, result.chunks.size)
        // Duplicate text on p2 must be dropped; Pass 1 must include note:5 before allowing 2nd page from ocr:10.
        assertTrue(result.chunks.any { it.stableSourceRef == "note:5" })
        assertTrue(result.chunks.any { it.stableSourceRef == "ocr:10:p1" })
        assertTrue(result.chunks.none { it.stableSourceRef == "ocr:10:p2" })
    }

    @Test
    fun enforcesStrictMaxChunksAndTokenBudget() {
        val candidates = (1..6).map { i ->
            RawKnowledgeSourceCandidate(
                sourceType = KnowledgeSourceType.NOTE,
                title = "Note $i",
                fullText = "Kotlin architecture guideline $i. " + (1..25).joinToString(" ") { "detail$it" },
                stableSourceRef = "note:$i",
                baseScore = 10.0 - i,
                updatedAtMillis = i.toLong()
            )
        }
        val result = selector.selectTopChunks(
            candidates = candidates,
            meaningfulTokens = listOf("kotlin"),
            maxChunks = 3,
            maxTokenBudget = 160
        )
        assertTrue(result.chunks.size <= 3)
        assertTrue(result.totalEstimatedTokens <= 160)
    }
}

