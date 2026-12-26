package com.prem.tejas.data.mapper

import com.prem.tejas.data.local.dao.ConversationSummaryRow
import com.prem.tejas.data.local.entity.ChatMessageEntity
import com.prem.tejas.data.local.entity.ConversationEntity
import com.prem.tejas.domain.model.ChatMessage
import com.prem.tejas.domain.model.Conversation
import com.prem.tejas.domain.model.ConversationSummary

object ConversationMapper {

    fun toDomain(entity: ConversationEntity): Conversation = Conversation(
        id = entity.id,
        title = entity.title,
        modelId = entity.modelId,
        modelDisplayName = entity.modelDisplayName,
        isPinned = entity.isPinned,
        createdAtMillis = entity.createdAtMillis,
        updatedAtMillis = entity.updatedAtMillis
    )

    fun toEntity(domain: Conversation): ConversationEntity = ConversationEntity(
        id = domain.id,
        title = domain.title,
        modelId = domain.modelId,
        modelDisplayName = domain.modelDisplayName,
        isPinned = domain.isPinned,
        createdAtMillis = domain.createdAtMillis,
        updatedAtMillis = domain.updatedAtMillis
    )

    fun toSummary(row: ConversationSummaryRow): ConversationSummary = ConversationSummary(
        id = row.id,
        title = row.title,
        lastMessagePreview = row.lastMessagePreview,
        lastMessageRole = row.lastMessageRole,
        messageCount = row.messageCount,
        modelDisplayName = row.modelDisplayName,
        isPinned = row.isPinned,
        createdAtMillis = row.createdAtMillis,
        updatedAtMillis = row.updatedAtMillis
    )

    fun toDomain(entity: ChatMessageEntity): ChatMessage = ChatMessage(
        id = entity.id,
        conversationId = entity.conversationId,
        role = entity.role,
        content = entity.content,
        status = entity.status,
        modelId = entity.modelId,
        errorCode = entity.errorCode,
        errorMessage = entity.errorMessage,
        promptTokens = entity.promptTokens,
        generatedTokens = entity.generatedTokens,
        durationMs = entity.durationMs,
        createdAtMillis = entity.createdAtMillis
    )

    fun toEntity(domain: ChatMessage): ChatMessageEntity = ChatMessageEntity(
        id = domain.id,
        conversationId = domain.conversationId,
        role = domain.role,
        content = domain.content,
        status = domain.status,
        modelId = domain.modelId,
        errorCode = domain.errorCode,
        errorMessage = domain.errorMessage,
        promptTokens = domain.promptTokens,
        generatedTokens = domain.generatedTokens,
        durationMs = domain.durationMs,
        createdAtMillis = domain.createdAtMillis
    )
}

