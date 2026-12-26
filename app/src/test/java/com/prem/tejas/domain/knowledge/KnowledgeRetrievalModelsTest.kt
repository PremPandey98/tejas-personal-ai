package com.prem.tejas.domain.knowledge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KnowledgeRetrievalModelsTest {

    @Test
    fun requestUsesApprovedDefaultsAndRejectsExcessiveLimits() {
        val req = KnowledgeRetrievalRequest(
            originalQuery = "Find my resume",
            normalizedQuery = "resume"
        )
        assertEquals(3, req.maxChunks)
        assertEquals(280, req.maxTokenBudget)
        assertNull(req.conversationContextHint)
    }

    @Test(expected = IllegalArgumentException::class)
    fun requestRejectsExcessiveChunkCount() {
        KnowledgeRetrievalRequest(
            originalQuery = "q",
            normalizedQuery = "q",
            maxChunks = 99
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun requestRejectsExcessiveTokenBudget() {
        KnowledgeRetrievalRequest(
            originalQuery = "q",
            normalizedQuery = "q",
            maxTokenBudget = 5000
        )
    }

    @Test
    fun chunkConvertsToCitationWithoutExposingInternalIds() {
        val chunk = KnowledgeChunk(
            sourceType = KnowledgeSourceType.OCR_PAGE,
            title = "Android Guide",
            excerpt = "Kotlin coroutines overview",
            pageNumber = 4,
            relevanceScore = 12.5,
            stableSourceRef = "ocr:guide:p4",
            estimatedTokens = 10
        )
        val citation = chunk.toCitation()
        assertEquals(KnowledgeSourceType.OCR_PAGE, citation.sourceType)
        assertEquals("Android Guide", citation.title)
        assertEquals(4, citation.pageNumber)
        assertEquals("ocr:guide:p4", citation.stableRef)
    }

    @Test
    fun resultFactoryStatesBehaveProperly() {
        assertFalse(KnowledgeRetrievalResult.EMPTY.isSuccess)
        assertFalse(KnowledgeRetrievalResult.DISABLED.isSuccess)
        assertFalse(KnowledgeRetrievalResult.NOT_APPLICABLE.isSuccess)
        assertFalse(KnowledgeRetrievalResult.INVALID_QUERY.isSuccess)
        val failed = KnowledgeRetrievalResult.failed()
        assertEquals(KnowledgeRetrievalStatus.FAILED, failed.status)
        assertTrue(!failed.safeMessage.isNullOrBlank())
    }
}

