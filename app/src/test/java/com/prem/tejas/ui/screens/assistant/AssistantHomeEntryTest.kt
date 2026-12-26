package com.prem.tejas.ui.screens.assistant

import androidx.lifecycle.SavedStateHandle
import com.prem.tejas.ai.modelmanager.domain.model.ActiveModelSnapshot
import com.prem.tejas.ai.modelmanager.domain.runtime.ActiveModelProvider
import com.prem.tejas.domain.conversation.ConversationGenerationController
import com.prem.tejas.domain.conversation.CreateConversationUseCase
import com.prem.tejas.domain.conversation.GenerationState
import com.prem.tejas.domain.conversation.RenameConversationUseCase
import com.prem.tejas.domain.conversation.SendMessageOutcome
import com.prem.tejas.domain.knowledge.KnowledgeCitation
import com.prem.tejas.domain.knowledge.KnowledgeSourceType
import com.prem.tejas.domain.memory.ExplicitMemoryIntentDetector
import com.prem.tejas.domain.memory.MemoryCandidate
import com.prem.tejas.domain.memory.MemoryConfirmationCoordinator
import com.prem.tejas.domain.memory.MemoryPersistenceResult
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
import com.prem.tejas.domain.model.ResolvedAssistantConfig
import com.prem.tejas.domain.preferences.AppPreferencesProvider
import com.prem.tejas.domain.preferences.AssistantPreferencesResolver
import com.prem.tejas.domain.repository.ConversationRepository
import com.prem.tejas.domain.repository.PersonalMemoryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AssistantHomeEntryTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun homeEntryStartsFreshConversationAndIgnoresDuplicateTokens() = runTest(testDispatcher) {
        val repo = FakeConversationRepository()
        val oldId = repo.createConversation("Previous Chat")
        repo.insertMessage(msg(1L, oldId, ChatMessageRole.USER, "Hello"))
        repo.insertMessage(msg(2L, oldId, ChatMessageRole.ASSISTANT, "Hi there!"))

        val vm = createViewModel(repo, FakeGenerationController(), SavedStateHandle())
        val job = launch { vm.uiState.collect {} }
        runCurrent()

        assertEquals(oldId, vm.uiState.value.conversationId)
        assertEquals(2, vm.uiState.value.messages.size)

        // First Home entry creates a brand-new empty conversation.
        vm.onHomeEntry(1L)
        runCurrent()
        val freshId = vm.uiState.value.conversationId!!
        assertNotEquals(oldId, freshId)
        assertTrue(vm.uiState.value.messages.isEmpty())
        assertEquals(2, repo.conversationCount())

        // Recomposition / repeated call with same token creates NO duplicate.
        vm.onHomeEntry(1L)
        vm.onHomeEntry(0L)
        vm.onHomeEntry(-5L)
        runCurrent()
        assertEquals(freshId, vm.uiState.value.conversationId)
        assertEquals(2, repo.conversationCount())

        // Second intentional Home entry creates another fresh conversation.
        vm.onHomeEntry(2L)
        runCurrent()
        val secondFreshId = vm.uiState.value.conversationId!!
        assertNotEquals(freshId, secondFreshId)
        assertNotEquals(oldId, secondFreshId)
        assertTrue(vm.uiState.value.messages.isEmpty())
        assertEquals(3, repo.conversationCount())

        // Previous conversation remains completely untouched and selectable from History.
        vm.selectConversation(oldId)
        runCurrent()
        assertEquals(oldId, vm.uiState.value.conversationId)
        assertEquals(2, vm.uiState.value.messages.size)
        assertEquals(3, repo.conversationCount())

        job.cancel()
    }

    @Test
    fun processRecreationWithSavedHomeTokenDoesNotCreateDuplicateConversation() = runTest(testDispatcher) {
        val repo = FakeConversationRepository()
        val oldId = repo.createConversation("Old Chat")
        val handle = SavedStateHandle()

        val vm1 = createViewModel(repo, FakeGenerationController(), handle)
        val job1 = launch { vm1.uiState.collect {} }
        runCurrent()

        vm1.onHomeEntry(1L)
        runCurrent()
        val freshId = vm1.uiState.value.conversationId!!
        assertNotEquals(oldId, freshId)
        assertEquals(2, repo.conversationCount())
        job1.cancel()

        // Simulate process death + recreation with restored SavedStateHandle.
        val vm2 = createViewModel(repo, FakeGenerationController(), handle)
        val job2 = launch { vm2.uiState.collect {} }
        runCurrent()

        vm2.onHomeEntry(1L)
        runCurrent()
        assertEquals(freshId, vm2.uiState.value.conversationId)
        assertEquals(2, repo.conversationCount())
        job2.cancel()
    }

    @Test
    fun activeGenerationAndCitationsDoNotLeakIntoFreshHomeConversation() = runTest(testDispatcher) {
        val repo = FakeConversationRepository()
        val gen = FakeGenerationController()
        val oldId = repo.createConversation("Active Chat")
        val citation = KnowledgeCitation(KnowledgeSourceType.NOTE, "Orion Plan", null, "note:1")
        repo.insertMessage(msg(10L, oldId, ChatMessageRole.USER, "Find my notes about Orion"))
        repo.insertMessage(msg(11L, oldId, ChatMessageRole.ASSISTANT, "Partial", ChatMessageStatus.STREAMING))

        gen.citations.value = mapOf(11L to listOf(citation))
        gen.state.value = GenerationState.Generating(
            requestId = "r1",
            conversationId = oldId,
            userMessageId = 10L,
            assistantMessageId = 11L,
            content = "Streaming secret content from old chat",
            modelId = "qwen2_5_1_5b",
            modelDisplayName = "Qwen2.5 1.5B",
            startedAtMillis = 1L,
            emittedChunkCount = 5
        )

        val vm = createViewModel(repo, gen, SavedStateHandle())
        val job = launch { vm.uiState.collect {} }
        runCurrent()

        assertEquals(oldId, vm.uiState.value.conversationId)
        assertEquals("Streaming secret content from old chat", vm.uiState.value.messages[1].content)
        assertEquals(listOf(citation), vm.uiState.value.messages[1].citations)

        // Open fresh chat from Home while generation is STILL active on oldId.
        vm.onHomeEntry(1L)
        runCurrent()
        val freshId = vm.uiState.value.conversationId!!
        assertNotEquals(oldId, freshId)
        assertTrue(vm.uiState.value.messages.isEmpty())
        assertTrue(vm.uiState.value.messages.none { it.isStreamingOverlay })
        assertTrue(vm.uiState.value.messages.all { it.citations.isEmpty() })

        // Returning to old chat preserves streaming overlay & exact citation association.
        vm.selectConversation(oldId)
        runCurrent()
        assertEquals("Streaming secret content from old chat", vm.uiState.value.messages[1].content)
        assertEquals(listOf(citation), vm.uiState.value.messages[1].citations)

        job.cancel()
    }

    private fun createViewModel(
        repo: ConversationRepository,
        gen: ConversationGenerationController,
        handle: SavedStateHandle
    ): AssistantViewModel {
        val config = AssistantPreferencesResolver.resolve(null)
        val prefs = object : AppPreferencesProvider {
            override fun observeResolvedConfig(): Flow<ResolvedAssistantConfig> = MutableStateFlow(config)
            override suspend fun getResolvedConfig(): ResolvedAssistantConfig = config
        }
        val activeModel = object : ActiveModelProvider {
            override val activeModelSnapshot: StateFlow<ActiveModelSnapshot> = MutableStateFlow(ActiveModelSnapshot())
        }
        val memCoordinator = MemoryConfirmationCoordinator(
            personalMemoryRepository = FakePersonalMemoryRepository(),
            timeoutScope = CoroutineScope(testDispatcher)
        )
        return AssistantViewModel(
            appPreferencesProvider = prefs,
            conversationRepository = repo,
            createConversationUseCase = CreateConversationUseCase(repo),
            renameConversationUseCase = RenameConversationUseCase(repo),
            generationController = gen,
            activeModelProvider = activeModel,
            savedStateHandle = handle,
            explicitMemoryIntentDetector = ExplicitMemoryIntentDetector(),
            memoryConfirmationCoordinator = memCoordinator
        )
    }

    private fun msg(
        id: Long,
        conversationId: Long,
        role: ChatMessageRole,
        content: String,
        status: ChatMessageStatus = ChatMessageStatus.COMPLETED
    ) = ChatMessage(
        id = id,
        conversationId = conversationId,
        role = role,
        content = content,
        status = status,
        modelId = null,
        errorCode = null,
        errorMessage = null,
        promptTokens = null,
        generatedTokens = null,
        durationMs = null,
        createdAtMillis = id * 100L
    )

    private class FakeGenerationController : ConversationGenerationController {
        val state = MutableStateFlow<GenerationState>(GenerationState.Idle)
        override val generationState: StateFlow<GenerationState> = state.asStateFlow()
        val citations = MutableStateFlow<Map<Long, List<KnowledgeCitation>>>(emptyMap())
        override val citationsByMessageId: StateFlow<Map<Long, List<KnowledgeCitation>>> = citations.asStateFlow()
        override suspend fun sendMessage(conversationId: Long, userText: String, reservedOutputTokens: Int): SendMessageOutcome =
            SendMessageOutcome.Accepted("r1", conversationId, 1L, 2L)
        override suspend fun cancelActiveGeneration() = Unit
        override suspend fun recoverInterruptedMessages(): Int = 0
    }

    private class FakeConversationRepository : ConversationRepository {
        private val conversations = MutableStateFlow<List<Conversation>>(emptyList())
        private val messagesByConv = MutableStateFlow<Map<Long, List<ChatMessage>>>(emptyMap())
        private var nextConvId = 1L
        private var nextMsgId = 100L

        fun conversationCount(): Int = conversations.value.size

        override fun observeConversationSummaries(): Flow<List<ConversationSummary>> = conversations.map { list ->
            list.sortedByDescending { it.updatedAtMillis }.map { c ->
                val msgs = messagesByConv.value[c.id].orEmpty()
                ConversationSummary(c.id, c.title, msgs.lastOrNull()?.content, msgs.lastOrNull()?.role, msgs.size, c.modelDisplayName, c.isPinned, c.createdAtMillis, c.updatedAtMillis)
            }
        }
        override fun observeConversation(id: Long): Flow<Conversation?> = conversations.map { it.firstOrNull { c -> c.id == id } }
        override suspend fun getConversation(id: Long): Conversation? = conversations.value.firstOrNull { it.id == id }
        override suspend fun createConversation(title: String, modelId: String?, modelDisplayName: String?, createdAtMillis: Long): Long {
            val id = nextConvId++
            conversations.value = conversations.value + Conversation(id, title, modelId, modelDisplayName, false, createdAtMillis, createdAtMillis)
            return id
        }
        override suspend fun renameConversation(id: Long, title: String, updatedAtMillis: Long) = Unit
        override suspend fun setPinned(id: Long, isPinned: Boolean, updatedAtMillis: Long) = Unit
        override suspend fun updateModelSnapshot(id: Long, modelId: String?, modelDisplayName: String?, updatedAtMillis: Long) = Unit
        override suspend fun touchUpdatedAt(id: Long, updatedAtMillis: Long) = Unit
        override suspend fun deleteConversation(id: Long): Int {
            conversations.value = conversations.value.filterNot { it.id == id }
            return 1
        }
        override fun observeMessages(conversationId: Long): Flow<List<ChatMessage>> = messagesByConv.map { it[conversationId].orEmpty() }
        override suspend fun getMessages(conversationId: Long): List<ChatMessage> = messagesByConv.value[conversationId].orEmpty()
        override suspend fun insertMessage(message: ChatMessage): Long {
            val assigned = if (message.id > 0L) message.id else nextMsgId++
            val stored = message.copy(id = assigned)
            val map = messagesByConv.value.toMutableMap()
            map[message.conversationId] = map[message.conversationId].orEmpty() + stored
            messagesByConv.value = map
            return assigned
        }
        override suspend fun updateStreamingContent(messageId: Long, content: String): Int = 1
        override suspend fun finalizeMessage(messageId: Long, conversationId: Long, content: String, status: ChatMessageStatus, errorCode: String?, errorMessage: String?, promptTokens: Int?, generatedTokens: Int?, durationMs: Long?, updatedAtMillis: Long): Int = 1
        override suspend fun recoverInterruptedMessages(errorCode: String, errorMessage: String): Int = 0
        override suspend fun createTurnPair(conversationId: Long, userContent: String, modelId: String?, modelDisplayName: String?, nowMillis: Long): ConversationTurnPair {
            val u = ChatMessage(nextMsgId++, conversationId, ChatMessageRole.USER, userContent, ChatMessageStatus.COMPLETED, null, null, null, null, null, null, nowMillis)
            val a = ChatMessage(nextMsgId++, conversationId, ChatMessageRole.ASSISTANT, "", ChatMessageStatus.STREAMING, modelId, null, null, null, null, null, nowMillis)
            insertMessage(u); insertMessage(a)
            return ConversationTurnPair(u, a)
        }
    }

    private class FakePersonalMemoryRepository : PersonalMemoryRepository {
        private val dummy = ProfileMemoryItem(1L, MemoryCategory.PREFERENCES, "Pref", "Kotlin", MemoryApprovalStatus.APPROVED, MemorySourceType.MANUAL, createdAtMillis = 1L, updatedAtMillis = 1L)
        override fun observeApprovedActiveMemories(nowMillis: Long): Flow<List<ProfileMemoryItem>> = MutableStateFlow(emptyList())
        override suspend fun getApprovedActiveMemories(nowMillis: Long): List<ProfileMemoryItem> = emptyList()
        override fun observePendingMemories(nowMillis: Long): Flow<List<ProfileMemoryItem>> = MutableStateFlow(emptyList())
        override suspend fun getPendingMemories(nowMillis: Long): List<ProfileMemoryItem> = emptyList()
        override suspend fun saveManualMemory(category: MemoryCategory, title: String, content: String, tags: List<String>, expiresAtMillis: Long?, nowMillis: Long): MemoryPersistenceResult = MemoryPersistenceResult.Saved(dummy)
        override suspend fun saveExplicitChatMemory(candidate: MemoryCandidate, nowMillis: Long): MemoryPersistenceResult = MemoryPersistenceResult.Saved(dummy)
        override suspend fun savePendingSuggestion(candidate: MemoryCandidate, nowMillis: Long): MemoryPersistenceResult = MemoryPersistenceResult.Saved(dummy)
        override suspend fun approvePendingMemory(memoryId: Long, nowMillis: Long, allowReplaceOnConflict: Boolean): MemoryPersistenceResult = MemoryPersistenceResult.Saved(dummy)
        override suspend fun rejectPendingMemory(memoryId: Long, nowMillis: Long): MemoryPersistenceResult = MemoryPersistenceResult.Saved(dummy)
        override suspend fun updateMemory(memoryId: Long, category: MemoryCategory, title: String, content: String, tags: List<String>, expiresAtMillis: Long?, nowMillis: Long): MemoryPersistenceResult = MemoryPersistenceResult.Saved(dummy)
        override suspend fun replaceMemory(oldMemoryId: Long, replacement: MemoryCandidate, nowMillis: Long): MemoryPersistenceResult = MemoryPersistenceResult.Saved(dummy)
        override suspend fun markMemoryUsed(memoryId: Long, usedAtMillis: Long) = Unit
        override suspend fun deleteMemory(memoryId: Long) = Unit
        override suspend fun clearAllMemories() = Unit
        override suspend fun handleConversationDeleted(conversationId: Long) = Unit
    }
}

