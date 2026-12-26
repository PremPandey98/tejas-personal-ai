package com.prem.tejas.data.mapper

import com.prem.tejas.data.local.dao.ConversationSummaryRow
import com.prem.tejas.data.local.entity.ChatMessageEntity
import com.prem.tejas.data.local.entity.ConversationEntity
import com.prem.tejas.domain.model.ChatMessage
import com.prem.tejas.domain.model.ChatMessageRole
import com.prem.tejas.domain.model.ChatMessageStatus
import com.prem.tejas.domain.model.Conversation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConversationMapperTest {

    @Test
    fun conversation_roundTripsAllFields() {
        val entity = ConversationEntity(
            id = 42L,
            title = "Morning Brief",
            modelId = "qwen2_5_1_5b",
            modelDisplayName = "Qwen2.5 1.5B",
            isPinned = true,
            createdAtMillis = 1_700_000_000_000L,
            updatedAtMillis = 1_700_000_500_000L
        )

        val domain: Conversation = ConversationMapper.toDomain(entity)
        assertEquals(42L, domain.id)
        assertEquals("Morning Brief", domain.title)
        assertEquals("qwen2_5_1_5b", domain.modelId)
        assertEquals("Qwen2.5 1.5B", domain.modelDisplayName)
        assertEquals(true, domain.isPinned)
        assertEquals(1_700_000_000_000L, domain.createdAtMillis)
        assertEquals(1_700_000_500_000L, domain.updatedAtMillis)
        assertEquals(entity, ConversationMapper.toEntity(domain))
    }

    @Test
    fun conversation_preservesNullableModelFields() {
        val entity = ConversationEntity(
            id = 7L,
            title = "No model",
            modelId = null,
            modelDisplayName = null,
            isPinned = false,
            createdAtMillis = 100L,
            updatedAtMillis = 200L
        )

        val domain = ConversationMapper.toDomain(entity)
        assertNull(domain.modelId)
        assertNull(domain.modelDisplayName)
        assertEquals(entity, ConversationMapper.toEntity(domain))
    }

    @Test
    fun summary_mapsPreviewRoleCountAndNulls() {
        val row = ConversationSummaryRow(
            id = 3L,
            title = "Empty chat",
            lastMessagePreview = null,
            lastMessageRole = null,
            messageCount = 0,
            modelId = null,
            modelDisplayName = null,
            isPinned = false,
            createdAtMillis = 100L,
            updatedAtMillis = 100L
        )

        val summary = ConversationMapper.toSummary(row)
        assertEquals(3L, summary.id)
        assertEquals("Empty chat", summary.title)
        assertNull(summary.lastMessagePreview)
        assertNull(summary.lastMessageRole)
        assertEquals(0, summary.messageCount)
        assertNull(summary.modelDisplayName)
        assertEquals(false, summary.isPinned)
        assertEquals(100L, summary.createdAtMillis)
        assertEquals(100L, summary.updatedAtMillis)
    }

    @Test
    fun chatMessage_roundTripsAllFieldsIncludingMetricsAndErrorMetadata() {
        val entity = ChatMessageEntity(
            id = 99L,
            conversationId = 12L,
            role = ChatMessageRole.ASSISTANT,
            content = "  Preserve exact whitespace  ",
            status = ChatMessageStatus.ERROR,
            modelId = "llama3_2_1b",
            errorCode = "CONTEXT_LIMIT_EXCEEDED",
            errorMessage = "Prompt exceeded 2048 tokens",
            promptTokens = 1800,
            generatedTokens = 248,
            durationMs = 4520L,
            createdAtMillis = 1_700_000_999_000L
        )

        val domain: ChatMessage = ConversationMapper.toDomain(entity)
        assertEquals(99L, domain.id)
        assertEquals(12L, domain.conversationId)
        assertEquals(ChatMessageRole.ASSISTANT, domain.role)
        assertEquals("  Preserve exact whitespace  ", domain.content)
        assertEquals(ChatMessageStatus.ERROR, domain.status)
        assertEquals("llama3_2_1b", domain.modelId)
        assertEquals("CONTEXT_LIMIT_EXCEEDED", domain.errorCode)
        assertEquals("Prompt exceeded 2048 tokens", domain.errorMessage)
        assertEquals(1800, domain.promptTokens)
        assertEquals(248, domain.generatedTokens)
        assertEquals(4520L, domain.durationMs)
        assertEquals(1_700_000_999_000L, domain.createdAtMillis)
        assertEquals(entity, ConversationMapper.toEntity(domain))
    }

    @Test
    fun chatMessage_preservesNullableMetadata() {
        val entity = ChatMessageEntity(
            id = 1L,
            conversationId = 1L,
            role = ChatMessageRole.USER,
            content = "Hi",
            status = ChatMessageStatus.COMPLETED,
            modelId = null,
            errorCode = null,
            errorMessage = null,
            promptTokens = null,
            generatedTokens = null,
            durationMs = null,
            createdAtMillis = 50L
        )

        val domain = ConversationMapper.toDomain(entity)
        assertNull(domain.modelId)
        assertNull(domain.errorCode)
        assertNull(domain.errorMessage)
        assertNull(domain.promptTokens)
        assertNull(domain.generatedTokens)
        assertNull(domain.durationMs)
    }
}

