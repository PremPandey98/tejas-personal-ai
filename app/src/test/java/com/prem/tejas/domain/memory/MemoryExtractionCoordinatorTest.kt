package com.prem.tejas.domain.memory

import com.prem.tejas.domain.model.ChatMessage
import com.prem.tejas.domain.model.ChatMessageRole
import com.prem.tejas.domain.model.ChatMessageStatus
import com.prem.tejas.domain.model.Conversation
import com.prem.tejas.domain.model.ConversationSummary
import com.prem.tejas.domain.model.ConversationTurnPair
import com.prem.tejas.domain.model.MemoryApprovalStatus
import com.prem.tejas.domain.model.MemoryCategory
import com.prem.tejas.domain.model.MemorySourceType
import com.prem.tejas.domain.model.ProfileMemoryItem
import com.prem.tejas.domain.model.UserProfile
import com.prem.tejas.domain.repository.ConversationRepository
import com.prem.tejas.domain.repository.PersonalMemoryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryExtractionCoordinatorTest {

    private class FakeConversationRepository(
        val existingIds: MutableSet<Long> = mutableSetOf(1L)
    ) : ConversationRepository {
        override fun observeConversationSummaries(): Flow<List<ConversationSummary>> = MutableStateFlow(emptyList())
        override fun observeConversation(id: Long): Flow<Conversation?> = MutableStateFlow(null)
        override suspend fun getConversation(id: Long): Conversation? =
            if (id in existingIds) {
                Conversation(id = id, title = "Chat", modelId = null, modelDisplayName = null, isPinned = false, createdAtMillis = 1L, updatedAtMillis = 1L)
            } else {
                null
            }
        override suspend fun createConversation(title: String, modelId: String?, modelDisplayName: String?, createdAtMillis: Long): Long = 1L
        override suspend fun renameConversation(id: Long, title: String, updatedAtMillis: Long) = Unit
        override suspend fun setPinned(id: Long, isPinned: Boolean, updatedAtMillis: Long) = Unit
        override suspend fun updateModelSnapshot(id: Long, modelId: String?, modelDisplayName: String?, updatedAtMillis: Long) = Unit
        override suspend fun touchUpdatedAt(id: Long, updatedAtMillis: Long) = Unit
        override suspend fun deleteConversation(id: Long): Int = if (existingIds.remove(id)) 1 else 0
        override fun observeMessages(conversationId: Long): Flow<List<ChatMessage>> = MutableStateFlow(emptyList())
        override suspend fun getMessages(conversationId: Long): List<ChatMessage> = emptyList()
        override suspend fun insertMessage(message: ChatMessage): Long = 1L
        override suspend fun updateStreamingContent(messageId: Long, content: String): Int = 1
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
        ): Int = 1
        override suspend fun recoverInterruptedMessages(errorCode: String, errorMessage: String): Int = 0
        override suspend fun createTurnPair(
            conversationId: Long,
            userContent: String,
            modelId: String?,
            modelDisplayName: String?,
            nowMillis: Long
        ): ConversationTurnPair = error("Not used")
    }

    private class FakeMemoryRepository : PersonalMemoryRepository {
        var memoryEnabled = true
        var autoExtractEnabled = true
        var shouldThrow = false
        var exceptionToThrow: Throwable? = null
        val items = mutableListOf<ProfileMemoryItem>()
        private var nextId = 1L

        override fun observeApprovedActiveMemories(nowMillis: Long): Flow<List<ProfileMemoryItem>> = MutableStateFlow(emptyList())
        override suspend fun getApprovedActiveMemories(nowMillis: Long): List<ProfileMemoryItem> {
            exceptionToThrow?.let { throw it }
            if (shouldThrow) throw IllegalStateException("DB read error")
            return items.filter { it.approvalStatus == MemoryApprovalStatus.APPROVED }
        }
        override fun observePendingMemories(nowMillis: Long): Flow<List<ProfileMemoryItem>> = MutableStateFlow(emptyList())
        override suspend fun getPendingMemories(nowMillis: Long): List<ProfileMemoryItem> {
            exceptionToThrow?.let { throw it }
            if (shouldThrow) throw IllegalStateException("DB read error")
            return items.filter { it.approvalStatus == MemoryApprovalStatus.PENDING_REVIEW }
        }
        override suspend fun saveManualMemory(
            category: MemoryCategory,
            title: String,
            content: String,
            tags: List<String>,
            expiresAtMillis: Long?,
            nowMillis: Long
        ): MemoryPersistenceResult = error("Not used")

        override suspend fun saveExplicitChatMemory(candidate: MemoryCandidate, nowMillis: Long): MemoryPersistenceResult = error("Not used")

        override suspend fun savePendingSuggestion(candidate: MemoryCandidate, nowMillis: Long): MemoryPersistenceResult {
            if (!memoryEnabled) return MemoryPersistenceResult.Disabled("MEMORY_DISABLED", "Memory is paused.")
            if (!autoExtractEnabled) return MemoryPersistenceResult.Disabled("AUTO_EXTRACT_DISABLED", "Auto extract disabled.")
            val item = ProfileMemoryItem(
                id = nextId++,
                category = candidate.category,
                title = candidate.title,
                content = candidate.content,
                approvalStatus = MemoryApprovalStatus.PENDING_REVIEW,
                sourceType = MemorySourceType.CONVERSATION_SUGGESTION,
                sourceConversationId = candidate.sourceConversationId,
                sourceMessageId = candidate.sourceMessageId,
                confidence = candidate.confidence,
                tags = candidate.tags.joinToString(",").takeIf { it.isNotBlank() },
                createdAtMillis = candidate.createdAtMillis,
                updatedAtMillis = nowMillis
            )
            items.add(item)
            return MemoryPersistenceResult.Saved(item)
        }

        override suspend fun approvePendingMemory(memoryId: Long, nowMillis: Long, allowReplaceOnConflict: Boolean): MemoryPersistenceResult = error("Not used")
        override suspend fun rejectPendingMemory(memoryId: Long, nowMillis: Long): MemoryPersistenceResult = error("Not used")
        override suspend fun updateMemory(memoryId: Long, category: MemoryCategory, title: String, content: String, tags: List<String>, expiresAtMillis: Long?, nowMillis: Long): MemoryPersistenceResult = error("Not used")
        override suspend fun replaceMemory(oldMemoryId: Long, replacement: MemoryCandidate, nowMillis: Long): MemoryPersistenceResult = error("Not used")
        override suspend fun markMemoryUsed(memoryId: Long, usedAtMillis: Long) = Unit
        override suspend fun deleteMemory(memoryId: Long) = Unit
        override suspend fun clearAllMemories() = Unit
        override suspend fun handleConversationDeleted(conversationId: Long) = Unit
    }

    @Test
    fun passiveSuggestionStartsPendingReviewAndNeverAutoApproves() = runTest {
        val convRepo = FakeConversationRepository()
        val memRepo = FakeMemoryRepository()
        val coordinator = MemoryExtractionCoordinator(
            conversationRepository = convRepo,
            personalMemoryRepository = memRepo,
            clockMillis = { 10_000L }
        )

        val result = coordinator.extractFromCompletedUserMessage(
            conversationId = 1L,
            userMessageId = 101L,
            userMessageText = "I prefer concise answers.",
            role = ChatMessageRole.USER
        )
        assertTrue(result is MemoryExtractionResult.SuggestionCreated)
        val saved = (result as MemoryExtractionResult.SuggestionCreated).memory
        assertEquals(MemoryApprovalStatus.PENDING_REVIEW, saved.approvalStatus)
        assertEquals(MemorySourceType.CONVERSATION_SUGGESTION, saved.sourceType)
    }

    @Test
    fun skipsDuplicatePendingSuggestionAndApprovedMemory() = runTest {
        val convRepo = FakeConversationRepository()
        val memRepo = FakeMemoryRepository()
        val coordinator = MemoryExtractionCoordinator(
            conversationRepository = convRepo,
            personalMemoryRepository = memRepo,
            clockMillis = { 10_000L }
        )

        val first = coordinator.extractFromCompletedUserMessage(
            conversationId = 1L,
            userMessageId = 101L,
            userMessageText = "I prefer concise answers.",
            role = ChatMessageRole.USER
        )
        assertTrue(first is MemoryExtractionResult.SuggestionCreated)

        val second = coordinator.extractFromCompletedUserMessage(
            conversationId = 1L,
            userMessageId = 102L,
            userMessageText = "I prefer concise answers.",
            role = ChatMessageRole.USER
        )
        assertTrue(second is MemoryExtractionResult.SkippedDuplicate)
        assertTrue((second as MemoryExtractionResult.SkippedDuplicate).isPending)
        assertEquals(1, memRepo.items.size)
    }

    @Test
    fun skipsWhenMemoryOrAutoExtractDisabled() = runTest {
        val convRepo = FakeConversationRepository()
        val memRepo = FakeMemoryRepository().apply { autoExtractEnabled = false }
        val coordinator = MemoryExtractionCoordinator(
            conversationRepository = convRepo,
            personalMemoryRepository = memRepo,
            clockMillis = { 10_000L }
        )

        val autoOff = coordinator.extractFromCompletedUserMessage(
            conversationId = 1L,
            userMessageId = 1L,
            userMessageText = "I prefer concise answers.",
            role = ChatMessageRole.USER
        )
        assertEquals(MemoryExtractionResult.SkippedAutoExtractDisabled, autoOff)

        memRepo.memoryEnabled = false
        val memOff = coordinator.extractFromCompletedUserMessage(
            conversationId = 1L,
            userMessageId = 2L,
            userMessageText = "I prefer concise answers.",
            role = ChatMessageRole.USER
        )
        assertEquals(MemoryExtractionResult.SkippedDisabled, memOff)
    }

    @Test
    fun skipsDeletedConversationAndAssistantMessages() = runTest {
        val convRepo = FakeConversationRepository(existingIds = mutableSetOf())
        val memRepo = FakeMemoryRepository()
        val coordinator = MemoryExtractionCoordinator(
            conversationRepository = convRepo,
            personalMemoryRepository = memRepo,
            clockMillis = { 10_000L }
        )

        val missing = coordinator.extractFromCompletedUserMessage(
            conversationId = 99L,
            userMessageId = 1L,
            userMessageText = "I prefer concise answers.",
            role = ChatMessageRole.USER
        )
        assertEquals(MemoryExtractionResult.SkippedConversationMissing, missing)

        val assistant = coordinator.extractFromCompletedUserMessage(
            conversationId = 99L,
            userMessageId = 2L,
            userMessageText = "I prefer concise answers.",
            role = ChatMessageRole.ASSISTANT
        )
        assertEquals(MemoryExtractionResult.NoCandidate, assistant)
    }

    @Test
    fun returnsErrorInsteadOfThrowingWhenRepositoryFails() = runTest {
        val convRepo = FakeConversationRepository()
        val memRepo = FakeMemoryRepository().apply { shouldThrow = true }
        val coordinator = MemoryExtractionCoordinator(
            conversationRepository = convRepo,
            personalMemoryRepository = memRepo,
            clockMillis = { 10_000L }
        )

        val result = coordinator.extractFromCompletedUserMessage(
            conversationId = 1L,
            userMessageId = 55L,
            userMessageText = "I prefer concise answers.",
            role = ChatMessageRole.USER
        )
        assertTrue(result is MemoryExtractionResult.Error)
    }

    @Test
    fun cancellationExceptionPropagatesAndAllowsRetry() = runTest {
        val convRepo = FakeConversationRepository()
        val memRepo = FakeMemoryRepository().apply {
            exceptionToThrow = CancellationException("cancelled by caller")
        }
        val coordinator = MemoryExtractionCoordinator(
            conversationRepository = convRepo,
            personalMemoryRepository = memRepo,
            clockMillis = { 10_000L }
        )

        var caughtCancellation = false
        try {
            coordinator.extractFromCompletedUserMessage(
                conversationId = 1L,
                userMessageId = 77L,
                userMessageText = "I prefer concise answers.",
                role = ChatMessageRole.USER
            )
        } catch (_: CancellationException) {
            caughtCancellation = true
        }
        assertTrue(caughtCancellation)

        // Because cancellation cleaned up inFlightKeys without marking processedKeys, retry must succeed.
        memRepo.exceptionToThrow = null
        val retried = coordinator.extractFromCompletedUserMessage(
            conversationId = 1L,
            userMessageId = 77L,
            userMessageText = "I prefer concise answers.",
            role = ChatMessageRole.USER
        )
        assertTrue(retried is MemoryExtractionResult.SuggestionCreated)
    }
}

