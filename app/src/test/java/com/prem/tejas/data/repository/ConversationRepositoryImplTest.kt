package com.prem.tejas.data.repository

import com.prem.tejas.data.local.DatabaseTransactionRunner
import com.prem.tejas.data.local.dao.ChatMessageDao
import com.prem.tejas.data.local.dao.ConversationDao
import com.prem.tejas.data.local.dao.ConversationSummaryRow
import com.prem.tejas.data.local.entity.ChatMessageEntity
import com.prem.tejas.data.local.entity.ConversationEntity
import com.prem.tejas.data.local.entity.ProfileMemoryEntity
import com.prem.tejas.domain.model.MemoryApprovalStatus
import com.prem.tejas.domain.model.MemoryCategory
import com.prem.tejas.domain.conversation.CreateConversationUseCase
import com.prem.tejas.domain.conversation.CreateTurnPairUseCase
import com.prem.tejas.domain.conversation.FinalizeMessageUseCase
import com.prem.tejas.domain.conversation.RecoverInterruptedMessagesUseCase
import com.prem.tejas.domain.conversation.RenameConversationUseCase
import com.prem.tejas.domain.model.ChatMessage
import com.prem.tejas.domain.model.ChatMessageRole
import com.prem.tejas.domain.model.ChatMessageStatus
import com.prem.tejas.domain.model.ConversationNotFoundException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConversationRepositoryImplTest {

    private class FakeStore {
        var nextConvId = 1L
        var nextMsgId = 1L
        val conversations = MutableStateFlow<Map<Long, ConversationEntity>>(emptyMap())
        val messages = MutableStateFlow<Map<Long, ChatMessageEntity>>(emptyMap())
        val profileDao = TestProfileDao()
        var failAssistantInsert = false

        val txRunner = object : DatabaseTransactionRunner {
            override suspend fun <T> runInTransaction(block: suspend () -> T): T {
                val convSnapshot = conversations.value
                val msgSnapshot = messages.value
                val nextConvSnapshot = nextConvId
                val nextMsgSnapshot = nextMsgId
                return try {
                    block()
                } catch (t: Throwable) {
                    // Simulate SQLite transaction rollback
                    conversations.value = convSnapshot
                    messages.value = msgSnapshot
                    nextConvId = nextConvSnapshot
                    nextMsgId = nextMsgSnapshot
                    throw t
                }
            }
        }

        val conversationDao = object : ConversationDao {
            override fun observeSummaries(): Flow<List<ConversationSummaryRow>> =
                conversations.map { convMap ->
                    val msgList = messages.value.values
                    convMap.values
                        .sortedWith(
                            compareByDescending<ConversationEntity> { it.isPinned }
                                .thenByDescending { it.updatedAtMillis }
                                .thenByDescending { it.id }
                        )
                        .map { conv ->
                            val convMsgs = msgList
                                .filter { it.conversationId == conv.id }
                                .sortedWith(compareBy<ChatMessageEntity> { it.createdAtMillis }.thenBy { it.id })
                            val last = convMsgs.lastOrNull()
                            ConversationSummaryRow(
                                id = conv.id,
                                title = conv.title,
                                lastMessagePreview = last?.content,
                                lastMessageRole = last?.role,
                                messageCount = convMsgs.size,
                                modelId = conv.modelId,
                                modelDisplayName = conv.modelDisplayName,
                                isPinned = conv.isPinned,
                                createdAtMillis = conv.createdAtMillis,
                                updatedAtMillis = conv.updatedAtMillis
                            )
                        }
                }

            override fun observeById(id: Long): Flow<ConversationEntity?> =
                conversations.map { it[id] }

            override suspend fun getById(id: Long): ConversationEntity? = conversations.value[id]

            override suspend fun insert(entity: ConversationEntity): Long {
                val id = if (entity.id == 0L) nextConvId++ else entity.id
                conversations.value = conversations.value + (id to entity.copy(id = id))
                return id
            }

            override suspend fun updateTitle(id: Long, title: String, updatedAtMillis: Long) {
                val existing = conversations.value[id] ?: return
                conversations.value = conversations.value +
                    (id to existing.copy(title = title, updatedAtMillis = updatedAtMillis))
            }

            override suspend fun setPinned(id: Long, isPinned: Boolean, updatedAtMillis: Long) {
                val existing = conversations.value[id] ?: return
                conversations.value = conversations.value +
                    (id to existing.copy(isPinned = isPinned, updatedAtMillis = updatedAtMillis))
            }

            override suspend fun updateModelSnapshot(
                id: Long,
                modelId: String?,
                modelDisplayName: String?,
                updatedAtMillis: Long
            ) {
                val existing = conversations.value[id] ?: return
                conversations.value = conversations.value +
                    (id to existing.copy(
                        modelId = modelId,
                        modelDisplayName = modelDisplayName,
                        updatedAtMillis = updatedAtMillis
                    ))
            }

            override suspend fun touchUpdatedAt(id: Long, updatedAtMillis: Long) {
                val existing = conversations.value[id] ?: return
                conversations.value = conversations.value +
                    (id to existing.copy(updatedAtMillis = updatedAtMillis))
            }

            override suspend fun deleteById(id: Long): Int {
                val existed = conversations.value.containsKey(id)
                if (!existed) return 0
                conversations.value = conversations.value - id
                // Simulate ON DELETE CASCADE
                messages.value = messages.value.filterValues { it.conversationId != id }
                return 1
            }
        }

        val chatMessageDao = object : ChatMessageDao {
            override fun observeMessages(conversationId: Long): Flow<List<ChatMessageEntity>> =
                messages.map { map ->
                    map.values
                        .filter { it.conversationId == conversationId }
                        .sortedWith(compareBy<ChatMessageEntity> { it.createdAtMillis }.thenBy { it.id })
                }

            override suspend fun getMessages(conversationId: Long): List<ChatMessageEntity> =
                messages.value.values
                    .filter { it.conversationId == conversationId }
                    .sortedWith(compareBy<ChatMessageEntity> { it.createdAtMillis }.thenBy { it.id })

            override suspend fun insert(entity: ChatMessageEntity): Long {
                if (failAssistantInsert && entity.role == ChatMessageRole.ASSISTANT) {
                    throw IllegalStateException("Simulated assistant insert failure")
                }
                val id = if (entity.id == 0L) nextMsgId++ else entity.id
                messages.value = messages.value + (id to entity.copy(id = id))
                return id
            }

            override suspend fun updateStreamingContent(id: Long, content: String): Int {
                val existing = messages.value[id] ?: return 0
                if (existing.status != ChatMessageStatus.STREAMING) return 0
                messages.value = messages.value + (id to existing.copy(content = content))
                return 1
            }

            override suspend fun finalizeMessage(
                id: Long,
                content: String,
                status: ChatMessageStatus,
                errorCode: String?,
                errorMessage: String?,
                promptTokens: Int?,
                generatedTokens: Int?,
                durationMs: Long?
            ): Int {
                val existing = messages.value[id] ?: return 0
                messages.value = messages.value + (
                    id to existing.copy(
                        content = content,
                        status = status,
                        errorCode = errorCode,
                        errorMessage = errorMessage,
                        promptTokens = promptTokens,
                        generatedTokens = generatedTokens,
                        durationMs = durationMs
                    )
                    )
                return 1
            }

            override suspend fun markStaleStreamingInterrupted(
                errorCode: String,
                errorMessage: String
            ): Int {
                var count = 0
                val updated = messages.value.mapValues { (_, msg) ->
                    if (msg.status == ChatMessageStatus.STREAMING) {
                        count++
                        msg.copy(
                            status = ChatMessageStatus.INTERRUPTED,
                            errorCode = errorCode,
                            errorMessage = errorMessage
                        )
                    } else {
                        msg
                    }
                }
                messages.value = updated
                return count
            }
        }
    }

    @Test
    fun conversationCrud_andSummaryOrderingWorkCorrectly() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = FakeStore()
        val repo = ConversationRepositoryImpl(
            store.conversationDao,
            store.chatMessageDao,
            store.profileDao,
            store.txRunner,
            dispatcher
        )

        val id1 = repo.createConversation("First", "m1", "Model 1", createdAtMillis = 1000L)
        val id2 = repo.createConversation("Second", "m1", "Model 1", createdAtMillis = 2000L)
        repo.setPinned(id1, isPinned = true, updatedAtMillis = 1500L)
        repo.renameConversation(id1, "  First Renamed  ", updatedAtMillis = 1600L)

        val conv1 = repo.getConversation(id1)
        assertNotNull(conv1)
        assertEquals("First Renamed", conv1?.title)
        assertEquals(true, conv1?.isPinned)

        val summaries = repo.observeConversationSummaries().first()
        assertEquals(listOf(id1, id2), summaries.map { it.id })
        assertEquals(0, summaries[0].messageCount)
        assertNull(summaries[0].lastMessagePreview)

        // Add message and confirm preview/count update
        repo.insertMessage(
            ChatMessage(
                id = 0L,
                conversationId = id2,
                role = ChatMessageRole.USER,
                content = "Hello world",
                status = ChatMessageStatus.COMPLETED,
                modelId = null,
                errorCode = null,
                errorMessage = null,
                promptTokens = null,
                generatedTokens = null,
                durationMs = null,
                createdAtMillis = 2100L
            )
        )
        val afterMsg = repo.observeConversationSummaries().first().first { it.id == id2 }
        assertEquals(1, afterMsg.messageCount)
        assertEquals("Hello world", afterMsg.lastMessagePreview)
        assertEquals(ChatMessageRole.USER, afterMsg.lastMessageRole)

        // Delete cascades messages and leaves unrelated conversations intact
        assertEquals(1, repo.deleteConversation(id2))
        assertNull(repo.getConversation(id2))
        assertTrue(repo.getMessages(id2).isEmpty())
        assertNotNull(repo.getConversation(id1))
    }

    @Test
    fun createTurnPair_succeedsAtomicallyAndUpdatesModelAndTimestamp() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = FakeStore()
        val repo = ConversationRepositoryImpl(
            store.conversationDao,
            store.chatMessageDao,
            store.profileDao,
            store.txRunner,
            dispatcher
        )

        val convId = repo.createConversation("Chat", null, null, createdAtMillis = 1000L)
        val pair = repo.createTurnPair(
            conversationId = convId,
            userContent = "What is Kotlin?",
            modelId = "qwen2_5_1_5b",
            modelDisplayName = "Qwen2.5 1.5B",
            nowMillis = 5000L
        )

        assertEquals(ChatMessageRole.USER, pair.userMessage.role)
        assertEquals(ChatMessageStatus.COMPLETED, pair.userMessage.status)
        assertEquals(ChatMessageRole.ASSISTANT, pair.assistantMessage.role)
        assertEquals(ChatMessageStatus.STREAMING, pair.assistantMessage.status)
        assertEquals("qwen2_5_1_5b", pair.assistantMessage.modelId)

        val updatedConv = repo.getConversation(convId)
        assertEquals(5000L, updatedConv?.updatedAtMillis)
        assertEquals("qwen2_5_1_5b", updatedConv?.modelId)
        assertEquals("Qwen2.5 1.5B", updatedConv?.modelDisplayName)
        assertEquals(2, repo.getMessages(convId).size)
    }

    @Test
    fun createTurnPair_missingParentRejectsWithoutInserts() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = FakeStore()
        val repo = ConversationRepositoryImpl(
            store.conversationDao,
            store.chatMessageDao,
            store.profileDao,
            store.txRunner,
            dispatcher
        )

        try {
            repo.createTurnPair(
                conversationId = 999L,
                userContent = "Hello",
                modelId = "m1",
                modelDisplayName = "Model 1",
                nowMillis = 1000L
            )
            fail("Expected ConversationNotFoundException")
        } catch (_: ConversationNotFoundException) {
            // Expected
        }
        assertTrue(store.messages.value.isEmpty())
    }

    @Test
    fun createTurnPair_assistantInsertFailureRollsBackUserMessageAndTimestamp() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = FakeStore()
        val repo = ConversationRepositoryImpl(
            store.conversationDao,
            store.chatMessageDao,
            store.profileDao,
            store.txRunner,
            dispatcher
        )

        val convId = repo.createConversation("Rollback test", null, null, createdAtMillis = 1000L)
        store.failAssistantInsert = true

        try {
            repo.createTurnPair(
                conversationId = convId,
                userContent = "Should roll back",
                modelId = "m1",
                modelDisplayName = "Model 1",
                nowMillis = 9000L
            )
            fail("Expected IllegalStateException")
        } catch (_: IllegalStateException) {
            // Expected
        }

        assertTrue("User message must be rolled back", repo.getMessages(convId).isEmpty())
        assertEquals(1000L, repo.getConversation(convId)?.updatedAtMillis)
        assertNull(repo.getConversation(convId)?.modelId)
    }

    @Test
    fun streamingUpdateFinalizeAndRecovery_behaveCorrectly() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = FakeStore()
        val repo = ConversationRepositoryImpl(
            store.conversationDao,
            store.chatMessageDao,
            store.profileDao,
            store.txRunner,
            dispatcher
        )

        val convId = repo.createConversation("Stream", "m1", "Model 1", createdAtMillis = 1000L)
        val pair = repo.createTurnPair(convId, "Hi", "m1", "Model 1", nowMillis = 2000L)

        assertEquals(1, repo.updateStreamingContent(pair.assistantMessage.id, "Hello"))
        assertEquals(0, repo.updateStreamingContent(pair.userMessage.id, "No overwrite"))

        val finalized = repo.finalizeMessage(
            messageId = pair.assistantMessage.id,
            conversationId = convId,
            content = "Hello there!",
            status = ChatMessageStatus.COMPLETED,
            promptTokens = 12,
            generatedTokens = 3,
            durationMs = 450L,
            updatedAtMillis = 2500L
        )
        assertEquals(1, finalized)
        assertEquals(2500L, repo.getConversation(convId)?.updatedAtMillis)

        // Subsequent streaming update must not overwrite completed message
        assertEquals(0, repo.updateStreamingContent(pair.assistantMessage.id, "Late chunk"))

        // Second turn left streaming should be recovered as INTERRUPTED
        val pair2 = repo.createTurnPair(convId, "Second", "m1", "Model 1", nowMillis = 3000L)
        assertEquals(1, repo.recoverInterruptedMessages())
        val messages = repo.getMessages(convId)
        val recovered = messages.first { it.id == pair2.assistantMessage.id }
        assertEquals(ChatMessageStatus.INTERRUPTED, recovered.status)
        assertEquals("INTERRUPTED", recovered.errorCode)
        assertEquals(ChatMessageStatus.COMPLETED, messages.first { it.id == pair.assistantMessage.id }.status)
    }

    @Test
    fun focusedUseCases_validateAndNormalizeInputs() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = FakeStore()
        val repo = ConversationRepositoryImpl(
            store.conversationDao,
            store.chatMessageDao,
            store.profileDao,
            store.txRunner,
            dispatcher
        )

        val create = CreateConversationUseCase(repo)
        val rename = RenameConversationUseCase(repo)
        val createTurn = CreateTurnPairUseCase(repo)
        val finalize = FinalizeMessageUseCase(repo)
        val recover = RecoverInterruptedMessagesUseCase(repo)

        val id = create(title = "   ", modelId = "m1", modelDisplayName = "Model 1", createdAtMillis = 100L)
        assertEquals(CreateConversationUseCase.DEFAULT_CONVERSATION_TITLE, repo.getConversation(id)?.title)

        rename(id, "  My   Custom   Chat  ", updatedAtMillis = 200L)
        assertEquals("My Custom Chat", repo.getConversation(id)?.title)

        val turn = createTurn(id, "  Hello TEJAS  ", "m1", "Model 1", nowMillis = 300L)
        assertEquals("Hello TEJAS", turn.userMessage.content)

        try {
            finalize(turn.assistantMessage.id, id, "text", ChatMessageStatus.STREAMING)
            fail("Expected IllegalArgumentException for STREAMING terminal status")
        } catch (_: IllegalArgumentException) {
            // Expected
        }

        assertEquals(1, recover())
        assertEquals(ChatMessageStatus.INTERRUPTED, repo.getMessages(id).last().status)
    }

    @Test
    fun coroutineCancellation_isPropagated() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val cancellingRunner = object : DatabaseTransactionRunner {
            override suspend fun <T> runInTransaction(block: suspend () -> T): T {
                throw CancellationException("cancelled")
            }
        }
        val store = FakeStore()
        val repo = ConversationRepositoryImpl(
            store.conversationDao,
            store.chatMessageDao,
            store.profileDao,
            cancellingRunner,
            dispatcher
        )

        try {
            repo.createTurnPair(1L, "Hi", "m1", "M1", nowMillis = 100L)
            fail("Expected CancellationException")
        } catch (_: CancellationException) {
            // Expected
        }
    }

    @Test
    fun deleteConversation_cleansPendingSuggestionsAndPreservesApprovedMemories() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = FakeStore()
        val repo = ConversationRepositoryImpl(
            store.conversationDao,
            store.chatMessageDao,
            store.profileDao,
            store.txRunner,
            dispatcher
        )

        val convId = repo.createConversation("Chat", "m1", "Model 1", createdAtMillis = 1000L)
        val pendingId = store.profileDao.insertMemoryItem(
            ProfileMemoryEntity(
                category = MemoryCategory.PERSONAL_CONTEXT,
                title = "Pending",
                normalizedTitle = "pending",
                content = "Suggested note",
                approvalStatus = MemoryApprovalStatus.PENDING_REVIEW,
                sourceConversationId = convId,
                sourceMessageId = 10L
            )
        )
        val approvedId = store.profileDao.insertMemoryItem(
            ProfileMemoryEntity(
                category = MemoryCategory.PREFERENCES,
                title = "Approved",
                normalizedTitle = "approved",
                content = "Confirmed pref",
                approvalStatus = MemoryApprovalStatus.APPROVED,
                sourceConversationId = convId,
                sourceMessageId = 11L
            )
        )

        assertEquals(1, repo.deleteConversation(convId))
        assertEquals(0, repo.deleteConversation(convId)) // idempotent
        assertNull(store.profileDao.getMemoryItemById(pendingId))
        val surviving = store.profileDao.getMemoryItemById(approvedId)
        assertNotNull(surviving)
        assertNull(surviving!!.sourceConversationId)
        assertNull(surviving.sourceMessageId)
    }
}

