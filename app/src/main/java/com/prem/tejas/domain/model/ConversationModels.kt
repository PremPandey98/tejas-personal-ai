package com.prem.tejas.domain.model

data class Conversation(
    val id: Long,
    val title: String,
    val modelId: String?,
    val modelDisplayName: String?,
    val isPinned: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

data class ConversationSummary(
    val id: Long,
    val title: String,
    val lastMessagePreview: String?,
    val lastMessageRole: ChatMessageRole?,
    val messageCount: Int,
    val modelDisplayName: String?,
    val isPinned: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

data class ChatMessage(
    val id: Long,
    val conversationId: Long,
    val role: ChatMessageRole,
    val content: String,
    val status: ChatMessageStatus,
    val modelId: String?,
    val errorCode: String?,
    val errorMessage: String?,
    val promptTokens: Int?,
    val generatedTokens: Int?,
    val durationMs: Long?,
    val createdAtMillis: Long
)

data class ConversationTurnPair(
    val userMessage: ChatMessage,
    val assistantMessage: ChatMessage
)

class ConversationNotFoundException(
    val conversationId: Long
) : IllegalArgumentException("Conversation $conversationId does not exist")

