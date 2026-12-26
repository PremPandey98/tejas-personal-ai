package com.prem.tejas.domain.repository

import com.prem.tejas.domain.model.ChatMessage
import com.prem.tejas.domain.model.ChatMessageStatus
import com.prem.tejas.domain.model.Conversation
import com.prem.tejas.domain.model.ConversationSummary
import com.prem.tejas.domain.model.ConversationTurnPair
import kotlinx.coroutines.flow.Flow

interface ConversationRepository {

    fun observeConversationSummaries(): Flow<List<ConversationSummary>>

    fun observeConversation(id: Long): Flow<Conversation?>

    suspend fun getConversation(id: Long): Conversation?

    suspend fun createConversation(
        title: String,
        modelId: String? = null,
        modelDisplayName: String? = null,
        createdAtMillis: Long = System.currentTimeMillis()
    ): Long

    suspend fun renameConversation(
        id: Long,
        title: String,
        updatedAtMillis: Long = System.currentTimeMillis()
    )

    suspend fun setPinned(
        id: Long,
        isPinned: Boolean,
        updatedAtMillis: Long = System.currentTimeMillis()
    )

    suspend fun updateModelSnapshot(
        id: Long,
        modelId: String?,
        modelDisplayName: String?,
        updatedAtMillis: Long = System.currentTimeMillis()
    )

    suspend fun touchUpdatedAt(
        id: Long,
        updatedAtMillis: Long = System.currentTimeMillis()
    )

    suspend fun deleteConversation(id: Long): Int

    fun observeMessages(conversationId: Long): Flow<List<ChatMessage>>

    suspend fun getMessages(conversationId: Long): List<ChatMessage>

    suspend fun insertMessage(message: ChatMessage): Long

    suspend fun updateStreamingContent(
        messageId: Long,
        content: String
    ): Int

    suspend fun finalizeMessage(
        messageId: Long,
        conversationId: Long,
        content: String,
        status: ChatMessageStatus,
        errorCode: String? = null,
        errorMessage: String? = null,
        promptTokens: Int? = null,
        generatedTokens: Int? = null,
        durationMs: Long? = null,
        updatedAtMillis: Long = System.currentTimeMillis()
    ): Int

    suspend fun recoverInterruptedMessages(
        errorCode: String = DEFAULT_INTERRUPTED_ERROR_CODE,
        errorMessage: String = DEFAULT_INTERRUPTED_ERROR_MESSAGE
    ): Int

    /**
     * Atomically verifies the parent conversation exists, inserts the user prompt (`COMPLETED`)
     * and the assistant placeholder (`STREAMING`), and updates the conversation timestamp/model
     * snapshot in a single database transaction.
     */
    suspend fun createTurnPair(
        conversationId: Long,
        userContent: String,
        modelId: String?,
        modelDisplayName: String?,
        nowMillis: Long = System.currentTimeMillis()
    ): ConversationTurnPair

    companion object {
        const val DEFAULT_INTERRUPTED_ERROR_CODE = "INTERRUPTED"
        const val DEFAULT_INTERRUPTED_ERROR_MESSAGE = "Generation was interrupted before completion."
    }
}

