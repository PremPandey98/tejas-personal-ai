package com.prem.tejas.data.repository

import com.prem.tejas.core.common.IoDispatcher
import com.prem.tejas.data.local.DatabaseTransactionRunner
import com.prem.tejas.data.local.dao.ChatMessageDao
import com.prem.tejas.data.local.dao.ConversationDao
import com.prem.tejas.data.local.dao.ProfileDao
import com.prem.tejas.data.local.entity.ChatMessageEntity
import com.prem.tejas.data.local.entity.ConversationEntity
import com.prem.tejas.data.mapper.ConversationMapper
import com.prem.tejas.domain.model.ChatMessage
import com.prem.tejas.domain.model.ChatMessageRole
import com.prem.tejas.domain.model.ChatMessageStatus
import com.prem.tejas.domain.model.Conversation
import com.prem.tejas.domain.model.ConversationNotFoundException
import com.prem.tejas.domain.model.ConversationSummary
import com.prem.tejas.domain.model.ConversationTurnPair
import com.prem.tejas.domain.repository.ConversationRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject

class ConversationRepositoryImpl @Inject constructor(
    private val conversationDao: ConversationDao,
    private val chatMessageDao: ChatMessageDao,
    private val profileDao: ProfileDao,
    private val transactionRunner: DatabaseTransactionRunner,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : ConversationRepository {

    override fun observeConversationSummaries(): Flow<List<ConversationSummary>> =
        conversationDao.observeSummaries().map { rows -> rows.map(ConversationMapper::toSummary) }

    override fun observeConversation(id: Long): Flow<Conversation?> {
        require(id > 0L) { "Conversation id must be positive" }
        return conversationDao.observeById(id).map { entity -> entity?.let(ConversationMapper::toDomain) }
    }

    override suspend fun getConversation(id: Long): Conversation? = withContext(ioDispatcher) {
        require(id > 0L) { "Conversation id must be positive" }
        conversationDao.getById(id)?.let(ConversationMapper::toDomain)
    }

    override suspend fun createConversation(
        title: String,
        modelId: String?,
        modelDisplayName: String?,
        createdAtMillis: Long
    ): Long = withContext(ioDispatcher) {
        val trimmedTitle = title.trim()
        require(trimmedTitle.isNotEmpty()) { "Conversation title must not be blank" }
        conversationDao.insert(
            ConversationEntity(
                title = trimmedTitle,
                modelId = modelId,
                modelDisplayName = modelDisplayName,
                isPinned = false,
                createdAtMillis = createdAtMillis,
                updatedAtMillis = createdAtMillis
            )
        )
    }

    override suspend fun renameConversation(
        id: Long,
        title: String,
        updatedAtMillis: Long
    ) = withContext(ioDispatcher) {
        require(id > 0L) { "Conversation id must be positive" }
        val trimmedTitle = title.trim()
        require(trimmedTitle.isNotEmpty()) { "Conversation title must not be blank" }
        conversationDao.updateTitle(id, trimmedTitle, updatedAtMillis)
    }

    override suspend fun setPinned(
        id: Long,
        isPinned: Boolean,
        updatedAtMillis: Long
    ) = withContext(ioDispatcher) {
        require(id > 0L) { "Conversation id must be positive" }
        conversationDao.setPinned(id, isPinned, updatedAtMillis)
    }

    override suspend fun updateModelSnapshot(
        id: Long,
        modelId: String?,
        modelDisplayName: String?,
        updatedAtMillis: Long
    ) = withContext(ioDispatcher) {
        require(id > 0L) { "Conversation id must be positive" }
        conversationDao.updateModelSnapshot(id, modelId, modelDisplayName, updatedAtMillis)
    }

    override suspend fun touchUpdatedAt(
        id: Long,
        updatedAtMillis: Long
    ) = withContext(ioDispatcher) {
        require(id > 0L) { "Conversation id must be positive" }
        conversationDao.touchUpdatedAt(id, updatedAtMillis)
    }

    override suspend fun deleteConversation(id: Long): Int = withContext(ioDispatcher) {
        require(id > 0L) { "Conversation id must be positive" }
        transactionRunner.runInTransaction {
            // Remove pending suggestions from this conversation and clear source links on
            // surviving approved/rejected memories atomically with conversation deletion.
            profileDao.handleConversationDeleted(id)
            conversationDao.deleteById(id)
        }
    }

    override fun observeMessages(conversationId: Long): Flow<List<ChatMessage>> {
        require(conversationId > 0L) { "Conversation id must be positive" }
        return chatMessageDao.observeMessages(conversationId)
            .map { entities -> entities.map(ConversationMapper::toDomain) }
    }

    override suspend fun getMessages(conversationId: Long): List<ChatMessage> =
        withContext(ioDispatcher) {
            require(conversationId > 0L) { "Conversation id must be positive" }
            chatMessageDao.getMessages(conversationId).map(ConversationMapper::toDomain)
        }

    override suspend fun insertMessage(message: ChatMessage): Long = withContext(ioDispatcher) {
        require(message.id >= 0L) { "Message id cannot be negative" }
        require(message.conversationId > 0L) { "Conversation id must be positive" }
        chatMessageDao.insert(ConversationMapper.toEntity(message))
    }

    override suspend fun updateStreamingContent(
        messageId: Long,
        content: String
    ): Int = withContext(ioDispatcher) {
        require(messageId > 0L) { "Message id must be positive" }
        chatMessageDao.updateStreamingContent(messageId, content)
    }

    override suspend fun finalizeMessage(
        messageId: Long,
        conversationId: Long,
        content: String,
        status: ChatMessageStatus,
        errorCode: String?,
        errorMessage: String?,
        promptTokens: Int?,
        generatedTokens: Int?,
        durationMs: Long?,
        updatedAtMillis: Long
    ): Int = withContext(ioDispatcher) {
        require(messageId > 0L) { "Message id must be positive" }
        require(conversationId > 0L) { "Conversation id must be positive" }
        require(status != ChatMessageStatus.STREAMING) {
            "Cannot finalize a message with STREAMING status"
        }
        transactionRunner.runInTransaction {
            val updated = chatMessageDao.finalizeMessage(
                id = messageId,
                content = content,
                status = status,
                errorCode = errorCode,
                errorMessage = errorMessage,
                promptTokens = promptTokens,
                generatedTokens = generatedTokens,
                durationMs = durationMs
            )
            if (updated > 0) {
                conversationDao.touchUpdatedAt(conversationId, updatedAtMillis)
            }
            updated
        }
    }

    override suspend fun recoverInterruptedMessages(
        errorCode: String,
        errorMessage: String
    ): Int = withContext(ioDispatcher) {
        chatMessageDao.markStaleStreamingInterrupted(
            errorCode = errorCode,
            errorMessage = errorMessage
        )
    }

    override suspend fun createTurnPair(
        conversationId: Long,
        userContent: String,
        modelId: String?,
        modelDisplayName: String?,
        nowMillis: Long
    ): ConversationTurnPair = withContext(ioDispatcher) {
        require(conversationId > 0L) { "Conversation id must be positive" }
        require(userContent.isNotBlank()) { "User message content must not be blank" }

        transactionRunner.runInTransaction {
            conversationDao.getById(conversationId)
                ?: throw ConversationNotFoundException(conversationId)

            val userEntity = ChatMessageEntity(
                conversationId = conversationId,
                role = ChatMessageRole.USER,
                content = userContent,
                status = ChatMessageStatus.COMPLETED,
                modelId = null,
                createdAtMillis = nowMillis
            )
            val userId = chatMessageDao.insert(userEntity)

            val assistantEntity = ChatMessageEntity(
                conversationId = conversationId,
                role = ChatMessageRole.ASSISTANT,
                content = "",
                status = ChatMessageStatus.STREAMING,
                modelId = modelId,
                createdAtMillis = nowMillis
            )
            val assistantId = chatMessageDao.insert(assistantEntity)

            if (modelId != null || modelDisplayName != null) {
                conversationDao.updateModelSnapshot(
                    id = conversationId,
                    modelId = modelId,
                    modelDisplayName = modelDisplayName,
                    updatedAtMillis = nowMillis
                )
            } else {
                conversationDao.touchUpdatedAt(conversationId, nowMillis)
            }

            ConversationTurnPair(
                userMessage = ConversationMapper.toDomain(userEntity.copy(id = userId)),
                assistantMessage = ConversationMapper.toDomain(assistantEntity.copy(id = assistantId))
            )
        }
    }
}

