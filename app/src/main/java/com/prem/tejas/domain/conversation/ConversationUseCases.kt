package com.prem.tejas.domain.conversation

import com.prem.tejas.domain.model.ChatMessageStatus
import com.prem.tejas.domain.model.ConversationTurnPair
import com.prem.tejas.domain.repository.ConversationRepository
import javax.inject.Inject

/**
 * Focused domain use cases for conversation operations that carry validation or normalization
 * beyond direct repository CRUD. Pure pass-through queries/toggles stay on
 * [ConversationRepository] following existing `:app` conventions.
 */
class CreateConversationUseCase @Inject constructor(
    private val repository: ConversationRepository
) {
    suspend operator fun invoke(
        title: String? = null,
        modelId: String? = null,
        modelDisplayName: String? = null,
        createdAtMillis: Long = System.currentTimeMillis()
    ): Long {
        val normalizedTitle = title
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: DEFAULT_CONVERSATION_TITLE
        return repository.createConversation(
            title = normalizedTitle,
            modelId = modelId,
            modelDisplayName = modelDisplayName,
            createdAtMillis = createdAtMillis
        )
    }

    companion object {
        const val DEFAULT_CONVERSATION_TITLE = "New conversation"
    }
}

class RenameConversationUseCase @Inject constructor(
    private val repository: ConversationRepository
) {
    suspend operator fun invoke(
        conversationId: Long,
        newTitle: String,
        updatedAtMillis: Long = System.currentTimeMillis()
    ) {
        require(conversationId > 0L) { "Conversation id must be positive" }
        val normalized = newTitle.trim().replace(Regex("\\s+"), " ")
        require(normalized.isNotEmpty()) { "Conversation title must not be blank" }
        val capped = if (normalized.length > MAX_TITLE_LENGTH) {
            normalized.take(MAX_TITLE_LENGTH).trimEnd()
        } else {
            normalized
        }
        repository.renameConversation(
            id = conversationId,
            title = capped,
            updatedAtMillis = updatedAtMillis
        )
    }

    companion object {
        const val MAX_TITLE_LENGTH = 80
    }
}

class CreateTurnPairUseCase @Inject constructor(
    private val repository: ConversationRepository
) {
    suspend operator fun invoke(
        conversationId: Long,
        userContent: String,
        modelId: String?,
        modelDisplayName: String?,
        nowMillis: Long = System.currentTimeMillis()
    ): ConversationTurnPair {
        require(conversationId > 0L) { "Conversation id must be positive" }
        val trimmedContent = userContent.trim()
        require(trimmedContent.isNotEmpty()) { "User message content must not be blank" }
        return repository.createTurnPair(
            conversationId = conversationId,
            userContent = trimmedContent,
            modelId = modelId,
            modelDisplayName = modelDisplayName,
            nowMillis = nowMillis
        )
    }
}

class FinalizeMessageUseCase @Inject constructor(
    private val repository: ConversationRepository
) {
    suspend operator fun invoke(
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
    ): Int {
        require(messageId > 0L) { "Message id must be positive" }
        require(conversationId > 0L) { "Conversation id must be positive" }
        require(status != ChatMessageStatus.STREAMING) {
            "FinalizeMessageUseCase requires a terminal status, not STREAMING"
        }
        return repository.finalizeMessage(
            messageId = messageId,
            conversationId = conversationId,
            content = content,
            status = status,
            errorCode = errorCode,
            errorMessage = errorMessage,
            promptTokens = promptTokens,
            generatedTokens = generatedTokens,
            durationMs = durationMs,
            updatedAtMillis = updatedAtMillis
        )
    }
}

class RecoverInterruptedMessagesUseCase @Inject constructor(
    private val repository: ConversationRepository
) {
    suspend operator fun invoke(): Int = repository.recoverInterruptedMessages(
        errorCode = ConversationRepository.DEFAULT_INTERRUPTED_ERROR_CODE,
        errorMessage = ConversationRepository.DEFAULT_INTERRUPTED_ERROR_MESSAGE
    )
}

