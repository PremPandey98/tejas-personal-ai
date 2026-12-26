package com.prem.tejas.ui.screens.assistant

import androidx.lifecycle.SavedStateHandle
import com.prem.tejas.ai.modelmanager.domain.model.ActiveModelSnapshot
import com.prem.tejas.ai.modelmanager.domain.model.ChecksumProvenance
import com.prem.tejas.ai.modelmanager.domain.model.InstalledModelRecord
import com.prem.tejas.ai.modelmanager.domain.model.InstalledSourceType
import com.prem.tejas.ai.modelmanager.domain.model.ModelCompatibilityStatus
import com.prem.tejas.ai.modelmanager.domain.model.ModelFormat
import com.prem.tejas.ai.modelmanager.domain.model.ModelVerificationStatus
import com.prem.tejas.ai.modelmanager.domain.runtime.ActiveModelProvider
import com.prem.tejas.ai.runtime.LoadedModelInfo
import com.prem.tejas.ai.runtime.RuntimeState
import com.prem.tejas.domain.conversation.ConversationError
import com.prem.tejas.domain.conversation.ConversationErrorCategory
import com.prem.tejas.domain.conversation.ConversationGenerationController
import com.prem.tejas.domain.conversation.CreateConversationUseCase
import com.prem.tejas.domain.conversation.GenerationState
import com.prem.tejas.domain.conversation.RenameConversationUseCase
import com.prem.tejas.domain.conversation.SendMessageOutcome
import com.prem.tejas.domain.memory.ExplicitMemoryIntentDetector
import com.prem.tejas.domain.memory.MemoryCandidate
import com.prem.tejas.domain.memory.MemoryConfirmationCoordinator
import com.prem.tejas.domain.memory.MemoryConfirmationState
import com.prem.tejas.domain.memory.MemoryPersistenceResult
import com.prem.tejas.domain.model.AiPersonalizationPreferences
import com.prem.tejas.domain.model.MemoryApprovalStatus
import com.prem.tejas.domain.model.MemoryCategory
import com.prem.tejas.domain.model.MemorySourceType
import com.prem.tejas.domain.model.ProfileMemoryItem
import com.prem.tejas.domain.repository.PersonalMemoryRepository
import com.prem.tejas.domain.model.ChatMessage
import com.prem.tejas.domain.model.ChatMessageRole
import com.prem.tejas.domain.model.ChatMessageStatus
import com.prem.tejas.domain.model.CommunicationStyle
import com.prem.tejas.domain.model.Conversation
import com.prem.tejas.domain.model.ConversationSummary
import com.prem.tejas.domain.model.ConversationTurnPair
import com.prem.tejas.domain.model.ProactivityLevel
import com.prem.tejas.domain.model.ResolvedAssistantConfig
import com.prem.tejas.domain.model.UserProfile
import com.prem.tejas.domain.model.VoiceInteractionMode
import com.prem.tejas.domain.preferences.AppPreferencesProvider
import com.prem.tejas.domain.preferences.AssistantPreferencesResolver
import com.prem.tejas.domain.repository.ConversationRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AssistantViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private class FakeAppPreferencesProvider(initial: UserProfile? = null) : AppPreferencesProvider {
        private val flow = MutableStateFlow(AssistantPreferencesResolver.resolve(initial))
        fun emitProfile(profile: UserProfile?) {
            flow.value = AssistantPreferencesResolver.resolve(profile)
        }
        override fun observeResolvedConfig(): Flow<ResolvedAssistantConfig> = flow
        override suspend fun getResolvedConfig(): ResolvedAssistantConfig = flow.value
    }

    private class FakeActiveModelProvider(initial: ActiveModelSnapshot) : ActiveModelProvider {
        val state = MutableStateFlow(initial)
        override val activeModelSnapshot: StateFlow<ActiveModelSnapshot> = state.asStateFlow()
    }

    private class FakeGenerationController : ConversationGenerationController {
        val state = MutableStateFlow<GenerationState>(GenerationState.Idle)
        override val generationState: StateFlow<GenerationState> = state.asStateFlow()

        var recoverCalls = 0
        var cancelCalls = 0
        val sentCalls = mutableListOf<Pair<Long, String>>()
        var nextOutcome: SendMessageOutcome = SendMessageOutcome.Accepted("r1", 1L, 1L, 2L)
        var sendGate: CompletableDeferred<Unit>? = null
        var throwOnSend: Throwable? = null

        override suspend fun sendMessage(
            conversationId: Long,
            userText: String,
            reservedOutputTokens: Int
        ): SendMessageOutcome {
            sentCalls.add(conversationId to userText)
            sendGate?.await()
            throwOnSend?.let { throw it }
            return nextOutcome
        }

        override suspend fun cancelActiveGeneration() {
            cancelCalls++
        }

        override suspend fun recoverInterruptedMessages(): Int {
            recoverCalls++
            return 0
        }
    }

    private class FakeConversationRepository : ConversationRepository {
        var nextConvId = 1L
        var nextMsgId = 1L
        val conversations = MutableStateFlow<Map<Long, Conversation>>(emptyMap())
        val messages = MutableStateFlow<Map<Long, ChatMessage>>(emptyMap())
        var createCount = 0
        val activeMessageCollectors = mutableMapOf<Long, Int>()
        val startedMessageCollectors = mutableListOf<Long>()
        val cancelledMessageCollectors = mutableListOf<Long>()

        override fun observeConversationSummaries(): Flow<List<ConversationSummary>> =
            conversations.map { map ->
                map.values
                    .sortedWith(compareByDescending<Conversation> { it.isPinned }.thenByDescending { it.updatedAtMillis }.thenByDescending { it.id })
                    .map { c ->
                        val cMsgs = messages.value.values.filter { it.conversationId == c.id }
                        val last = cMsgs.lastOrNull()
                        ConversationSummary(
                            id = c.id,
                            title = c.title,
                            lastMessagePreview = last?.content,
                            lastMessageRole = last?.role,
                            messageCount = cMsgs.size,
                            modelDisplayName = c.modelDisplayName,
                            isPinned = c.isPinned,
                            createdAtMillis = c.createdAtMillis,
                            updatedAtMillis = c.updatedAtMillis
                        )
                    }
            }

        override fun observeConversation(id: Long): Flow<Conversation?> = conversations.map { it[id] }
        override suspend fun getConversation(id: Long): Conversation? = conversations.value[id]

        override suspend fun createConversation(title: String, modelId: String?, modelDisplayName: String?, createdAtMillis: Long): Long {
            createCount++
            val id = nextConvId++
            conversations.value = conversations.value + (
                id to Conversation(id, title, modelId, modelDisplayName, false, createdAtMillis, createdAtMillis)
                )
            return id
        }

        override suspend fun renameConversation(id: Long, title: String, updatedAtMillis: Long) {
            val c = conversations.value[id] ?: return
            conversations.value = conversations.value + (id to c.copy(title = title, updatedAtMillis = updatedAtMillis))
        }

        override suspend fun setPinned(id: Long, isPinned: Boolean, updatedAtMillis: Long) {
            val c = conversations.value[id] ?: return
            conversations.value = conversations.value + (id to c.copy(isPinned = isPinned, updatedAtMillis = updatedAtMillis))
        }
        override suspend fun updateModelSnapshot(id: Long, modelId: String?, modelDisplayName: String?, updatedAtMillis: Long) = Unit
        override suspend fun touchUpdatedAt(id: Long, updatedAtMillis: Long) = Unit

        override suspend fun deleteConversation(id: Long): Int {
            if (!conversations.value.containsKey(id)) return 0
            conversations.value = conversations.value - id
            messages.value = messages.value.filterValues { it.conversationId != id }
            return 1
        }

        override fun observeMessages(conversationId: Long): Flow<List<ChatMessage>> =
            messages.map { map ->
                map.values.filter { it.conversationId == conversationId }
                    .sortedWith(compareBy<ChatMessage> { it.createdAtMillis }.thenBy { it.id })
            }
                .onStart {
                    startedMessageCollectors.add(conversationId)
                    activeMessageCollectors[conversationId] =
                        (activeMessageCollectors[conversationId] ?: 0) + 1
                }
                .onCompletion { cause ->
                    activeMessageCollectors[conversationId] =
                        ((activeMessageCollectors[conversationId] ?: 1) - 1).coerceAtLeast(0)
                    if (cause != null) {
                        cancelledMessageCollectors.add(conversationId)
                    }
                }

        override suspend fun getMessages(conversationId: Long): List<ChatMessage> =
            messages.value.values.filter { it.conversationId == conversationId }

        override suspend fun insertMessage(message: ChatMessage): Long {
            val id = if (message.id == 0L) nextMsgId++ else message.id
            messages.value = messages.value + (id to message.copy(id = id))
            return id
        }

        override suspend fun updateStreamingContent(messageId: Long, content: String): Int = 0
        override suspend fun finalizeMessage(
            messageId: Long, conversationId: Long, content: String, status: ChatMessageStatus,
            errorCode: String?, errorMessage: String?, promptTokens: Int?, generatedTokens: Int?,
            durationMs: Long?, updatedAtMillis: Long
        ): Int = 0
        override suspend fun recoverInterruptedMessages(errorCode: String, errorMessage: String): Int = 0
        override suspend fun createTurnPair(
            conversationId: Long, userContent: String, modelId: String?, modelDisplayName: String?, nowMillis: Long
        ): ConversationTurnPair = error("Not used in ViewModel tests")
    }

    private val model = InstalledModelRecord(
        modelId = "qwen2_5_1_5b",
        catalogId = "qwen2_5_1_5b",
        displayName = "Qwen2.5 1.5B",
        family = "Qwen2.5",
        parameterSize = "1.54B",
        quantization = "Q4_K_M",
        modelFormat = ModelFormat.GGUF,
        architecture = "qwen2",
        managedRelativePath = "qwen.gguf",
        fileSizeBytes = 1_000_000_000L,
        sha256Hash = "abc",
        checksumProvenance = ChecksumProvenance.PUBLISHER_VERIFIED,
        publisher = "Qwen",
        licenseName = "Apache-2.0",
        licenseUrl = null,
        sourceType = InstalledSourceType.CATALOG_DOWNLOAD,
        sourceDisplayName = null,
        installedAtMillis = 1L,
        lastUsedAtMillis = null,
        lastVerifiedAtMillis = 1L,
        verificationStatus = ModelVerificationStatus.VERIFIED_PUBLISHER,
        compatibilityStatus = ModelCompatibilityStatus.VERIFIED_RECOMMENDED,
        ggufVersion = 3,
        recommendedContextLength = 2048,
        recommendedThreads = 4,
        expectedPeakRamBytes = 2_000_000_000L
    )

    private val readySnapshot = ActiveModelSnapshot(
        residentModel = model,
        preferredModel = model,
        runtimeState = RuntimeState.Ready(
            LoadedModelInfo("/models/qwen.gguf", 1_000_000_000L, 3, 100L, 2048, 4, 151936, 32768, true, true, 500.0)
        ),
        activeResidentModelCount = 1
    )

    private class FakePersonalMemoryRepository : PersonalMemoryRepository {
        var memoryEnabled = true
        var saveExplicitCalls = 0
        val savedItems = mutableListOf<ProfileMemoryItem>()
        private var nextId = 1L

        override fun observeApprovedActiveMemories(nowMillis: Long): Flow<List<ProfileMemoryItem>> =
            MutableStateFlow(savedItems.filter { it.approvalStatus == MemoryApprovalStatus.APPROVED })
        override suspend fun getApprovedActiveMemories(nowMillis: Long): List<ProfileMemoryItem> =
            savedItems.filter { it.approvalStatus == MemoryApprovalStatus.APPROVED }
        override fun observePendingMemories(nowMillis: Long): Flow<List<ProfileMemoryItem>> =
            MutableStateFlow(savedItems.filter { it.approvalStatus == MemoryApprovalStatus.PENDING_REVIEW })
        override suspend fun getPendingMemories(nowMillis: Long): List<ProfileMemoryItem> =
            savedItems.filter { it.approvalStatus == MemoryApprovalStatus.PENDING_REVIEW }
        override suspend fun saveManualMemory(category: MemoryCategory, title: String, content: String, tags: List<String>, expiresAtMillis: Long?, nowMillis: Long): MemoryPersistenceResult = error("Not used")
        override suspend fun saveExplicitChatMemory(candidate: MemoryCandidate, nowMillis: Long): MemoryPersistenceResult {
            saveExplicitCalls++
            if (!memoryEnabled) {
                return MemoryPersistenceResult.Disabled("MEMORY_DISABLED", "Memory is paused.")
            }
            val item = ProfileMemoryItem(
                id = nextId++,
                category = candidate.category,
                title = candidate.title,
                content = candidate.content,
                approvalStatus = MemoryApprovalStatus.APPROVED,
                sourceType = MemorySourceType.EXPLICIT_CHAT_COMMAND,
                sourceConversationId = candidate.sourceConversationId,
                sourceMessageId = candidate.sourceMessageId,
                confidence = candidate.confidence,
                tags = candidate.tags.joinToString(",").takeIf { it.isNotBlank() },
                createdAtMillis = candidate.createdAtMillis,
                updatedAtMillis = nowMillis
            )
            savedItems.add(item)
            return MemoryPersistenceResult.Saved(item)
        }
        override suspend fun savePendingSuggestion(candidate: MemoryCandidate, nowMillis: Long): MemoryPersistenceResult = error("Not used")
        override suspend fun approvePendingMemory(memoryId: Long, nowMillis: Long, allowReplaceOnConflict: Boolean): MemoryPersistenceResult = error("Not used")
        override suspend fun rejectPendingMemory(memoryId: Long, nowMillis: Long): MemoryPersistenceResult = error("Not used")
        override suspend fun updateMemory(memoryId: Long, category: MemoryCategory, title: String, content: String, tags: List<String>, expiresAtMillis: Long?, nowMillis: Long): MemoryPersistenceResult = error("Not used")
        override suspend fun replaceMemory(oldMemoryId: Long, replacement: MemoryCandidate, nowMillis: Long): MemoryPersistenceResult = error("Not used")
        override suspend fun markMemoryUsed(memoryId: Long, usedAtMillis: Long) = Unit
        override suspend fun deleteMemory(memoryId: Long) = Unit
        override suspend fun clearAllMemories() = Unit
        override suspend fun handleConversationDeleted(conversationId: Long) = Unit
    }

    private fun createVm(
        prefs: AppPreferencesProvider = FakeAppPreferencesProvider(),
        repo: FakeConversationRepository = FakeConversationRepository(),
        controller: FakeGenerationController = FakeGenerationController(),
        modelProvider: FakeActiveModelProvider = FakeActiveModelProvider(readySnapshot),
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
        intentDetector: ExplicitMemoryIntentDetector = ExplicitMemoryIntentDetector(),
        confirmationCoordinator: MemoryConfirmationCoordinator = MemoryConfirmationCoordinator(
            personalMemoryRepository = FakePersonalMemoryRepository()
        )
    ) = AssistantViewModel(
        appPreferencesProvider = prefs,
        conversationRepository = repo,
        createConversationUseCase = CreateConversationUseCase(repo),
        renameConversationUseCase = RenameConversationUseCase(repo),
        generationController = controller,
        activeModelProvider = modelProvider,
        savedStateHandle = savedStateHandle,
        explicitMemoryIntentDetector = intentDetector,
        memoryConfirmationCoordinator = confirmationCoordinator
    )

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initialization recovers stale messages and creates one conversation when empty`() = runTest(testDispatcher) {
        val repo = FakeConversationRepository()
        val controller = FakeGenerationController()
        val vm = createVm(repo = repo, controller = controller)
        val collectJob = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(1, controller.recoverCalls)
        assertEquals(1, repo.createCount)
        assertEquals(1L, vm.uiState.value.conversationId)
        assertEquals(AssistantScreenStatus.EMPTY, vm.uiState.value.status)
        collectJob.cancel()
    }

    @Test
    fun `initialization honors saved conversation id and handles deleted selected conversation`() = runTest(testDispatcher) {
        val repo = FakeConversationRepository()
        val c1 = repo.createConversation("Chat 1", "qwen2_5_1_5b", "Qwen2.5 1.5B", 1000L)
        val c2 = repo.createConversation("Chat 2", "qwen2_5_1_5b", "Qwen2.5 1.5B", 2000L)
        repo.insertMessage(ChatMessage(0, c1, ChatMessageRole.USER, "In Chat 1", ChatMessageStatus.COMPLETED, null, null, null, null, null, null, 1100L))
        repo.insertMessage(ChatMessage(0, c2, ChatMessageRole.USER, "In Chat 2", ChatMessageStatus.COMPLETED, null, null, null, null, null, null, 2100L))

        val vm = createVm(repo = repo, savedStateHandle = SavedStateHandle(mapOf(AssistantViewModel.KEY_CONVERSATION_ID to c1)))
        val collectJob = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(c1, vm.uiState.value.conversationId)
        assertEquals(listOf("In Chat 1"), vm.uiState.value.messages.map { it.content })

        // Deleting c1 switches cleanly to c2 without mixing messages
        repo.deleteConversation(c1)
        advanceUntilIdle()
        assertEquals(c2, vm.uiState.value.conversationId)
        assertEquals(listOf("In Chat 2"), vm.uiState.value.messages.map { it.content })
        collectJob.cancel()
    }

    @Test
    fun `sendMessage validates model availability rejects busy and preserves input on failure`() = runTest(testDispatcher) {
        val repo = FakeConversationRepository()
        val controller = FakeGenerationController()
        val modelProvider = FakeActiveModelProvider(ActiveModelSnapshot()) // no model selected
        val vm = createVm(repo = repo, controller = controller, modelProvider = modelProvider)
        val collectJob = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        vm.updateInputText("Hello TEJAS")
        vm.sendMessage()
        advanceUntilIdle()
        assertTrue("No-model state must block send", controller.sentCalls.isEmpty())
        assertEquals("Hello TEJAS", vm.uiState.value.inputText)

        // Now mark model ready and simulate rejection -> input preserved
        modelProvider.state.value = readySnapshot
        controller.nextOutcome = SendMessageOutcome.Rejected(
            ConversationError(ConversationErrorCategory.RUNTIME_BUSY, "RUNTIME_BUSY", "Busy")
        )
        advanceUntilIdle()

        vm.sendMessage()
        advanceUntilIdle()
        assertEquals(1, controller.sentCalls.size)
        assertEquals("Hello TEJAS", vm.uiState.value.inputText)
        assertEquals("Busy", vm.uiState.value.uiError)

        // Now accept -> input cleared
        controller.nextOutcome = SendMessageOutcome.Accepted("r2", vm.uiState.value.conversationId!!, 1L, 2L)
        vm.sendMessage()
        advanceUntilIdle()
        assertEquals("", vm.uiState.value.inputText)
        collectJob.cancel()
    }

    @Test
    fun `streaming overlay merges live tokens without duplicating persisted placeholder`() = runTest(testDispatcher) {
        val repo = FakeConversationRepository()
        val cId = repo.createConversation("Stream", "qwen2_5_1_5b", "Qwen2.5 1.5B", 1000L)
        repo.insertMessage(ChatMessage(1L, cId, ChatMessageRole.USER, "Hi", ChatMessageStatus.COMPLETED, null, null, null, null, null, null, 1100L))
        repo.insertMessage(ChatMessage(2L, cId, ChatMessageRole.ASSISTANT, "", ChatMessageStatus.STREAMING, "qwen2_5_1_5b", null, null, null, null, null, 1200L))

        val controller = FakeGenerationController()
        val vm = createVm(repo = repo, controller = controller)
        val collectJob = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        controller.state.value = GenerationState.Generating(
            requestId = "req-1",
            conversationId = cId,
            userMessageId = 1L,
            assistantMessageId = 2L,
            content = "Hello live!",
            modelId = "qwen2_5_1_5b",
            modelDisplayName = "Qwen2.5 1.5B",
            startedAtMillis = 1200L,
            emittedChunkCount = 2
        )
        advanceUntilIdle()

        assertEquals(2, vm.uiState.value.messages.size)
        assertEquals("Hello live!", vm.uiState.value.messages[1].content)
        assertTrue(vm.uiState.value.messages[1].isStreamingOverlay)
        assertTrue(vm.uiState.value.canCancelGeneration)

        controller.state.value = GenerationState.Idle
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isGenerating)
        collectJob.cancel()
    }

    @Test
    fun `assistant viewmodel reacts to live preference updates and text only voice policy`() = runTest(testDispatcher) {
        val prefs = FakeAppPreferencesProvider()
        val vm = createVm(prefs = prefs)
        val collectJob = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        prefs.emitProfile(
            UserProfile(
                aiPersonalization = AiPersonalizationPreferences(
                    preferredLanguageCode = "hi",
                    communicationStyle = CommunicationStyle.DIRECT,
                    voiceInteractionMode = VoiceInteractionMode.TEXT_ONLY,
                    proactivityLevel = ProactivityLevel.ON_DEMAND
                )
            )
        )
        advanceUntilIdle()

        assertEquals("hi", vm.uiState.value.resolvedConfig.preferredLanguage.code)
        assertFalse(vm.uiState.value.resolvedConfig.voicePolicy.isVoiceInputAllowed)

        val notices = mutableListOf<String>()
        val eventJob = launch {
            val event = vm.events.first()
            if (event is AssistantUiEvent.ShowNotice) notices += event.message
        }
        vm.onVoiceInputRequested()
        advanceUntilIdle()
        eventJob.cancel()

        assertEquals(listOf("Voice input is disabled in Text Only mode"), notices)
        collectJob.cancel()
    }

    @Test
    fun `initialization without saved id selects most recently updated conversation`() = runTest(testDispatcher) {
        val repo = FakeConversationRepository()
        repo.createConversation("Older", "qwen2_5_1_5b", "Qwen2.5 1.5B", createdAtMillis = 1000L)
        val newest = repo.createConversation("Newest", "qwen2_5_1_5b", "Qwen2.5 1.5B", createdAtMillis = 3000L)

        val vm = createVm(repo = repo)
        val collectJob = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(newest, vm.uiState.value.conversationId)
        assertEquals(0, repo.conversations.value.size - 2)
        collectJob.cancel()
    }

    @Test
    fun `reinitialization after recreation does not create another blank conversation`() = runTest(testDispatcher) {
        val repo = FakeConversationRepository()
        val vm1 = createVm(repo = repo)
        val job1 = launch { vm1.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(1, repo.createCount)
        val firstId = vm1.uiState.value.conversationId
        job1.cancel()

        // Simulate recreation with a new ViewModel instance backed by the same repository
        val vm2 = createVm(repo = repo)
        val job2 = launch { vm2.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(1, repo.createCount)
        assertEquals(firstId, vm2.uiState.value.conversationId)
        job2.cancel()
    }

    @Test
    fun `invalid saved conversation ids fall back safely`() = runTest(testDispatcher) {
        val repo = FakeConversationRepository()
        val existing = repo.createConversation("Valid", "qwen2_5_1_5b", "Qwen2.5 1.5B", createdAtMillis = 1000L)

        val vmNegative = createVm(
            repo = repo,
            savedStateHandle = SavedStateHandle(mapOf(AssistantViewModel.KEY_CONVERSATION_ID to -5L))
        )
        val j1 = launch { vmNegative.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(existing, vmNegative.uiState.value.conversationId)
        j1.cancel()

        val vmMissing = createVm(
            repo = repo,
            savedStateHandle = SavedStateHandle(mapOf(AssistantViewModel.KEY_CONVERSATION_ID to 999L))
        )
        val j2 = launch { vmMissing.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(existing, vmMissing.uiState.value.conversationId)
        j2.cancel()
    }

    @Test
    fun `switching conversations cancels previous collector and never mixes messages`() = runTest(testDispatcher) {
        val repo = FakeConversationRepository()
        val c1 = repo.createConversation("Chat 1", "qwen2_5_1_5b", "Qwen2.5 1.5B", 1000L)
        val c2 = repo.createConversation("Chat 2", "qwen2_5_1_5b", "Qwen2.5 1.5B", 2000L)
        repo.insertMessage(ChatMessage(0, c1, ChatMessageRole.USER, "Msg C1", ChatMessageStatus.COMPLETED, null, null, null, null, null, null, 1100L))
        repo.insertMessage(ChatMessage(0, c2, ChatMessageRole.USER, "Msg C2", ChatMessageStatus.COMPLETED, null, null, null, null, null, null, 2100L))

        val vm = createVm(repo = repo)
        val collectJob = launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(c2, vm.uiState.value.conversationId)
        assertEquals(listOf("Msg C2"), vm.uiState.value.messages.map { it.content })

        vm.selectConversation(c1)
        advanceUntilIdle()
        assertEquals(c1, vm.uiState.value.conversationId)
        assertEquals(listOf("Msg C1"), vm.uiState.value.messages.map { it.content })
        assertTrue("Previous collector for c2 must be cancelled", repo.cancelledMessageCollectors.contains(c2))

        // Emitting a new message into c2 must not appear while viewing c1
        repo.insertMessage(ChatMessage(0, c2, ChatMessageRole.ASSISTANT, "Late C2", ChatMessageStatus.COMPLETED, "qwen2_5_1_5b", null, null, null, null, null, 2200L))
        advanceUntilIdle()
        assertEquals(listOf("Msg C1"), vm.uiState.value.messages.map { it.content })
        collectJob.cancel()
    }

    @Test
    fun `rapid duplicate sends invoke controller once and release sendInFlight afterward`() = runTest(testDispatcher) {
        val repo = FakeConversationRepository()
        val controller = FakeGenerationController()
        val gate = CompletableDeferred<Unit>()
        controller.sendGate = gate

        val vm = createVm(repo = repo, controller = controller)
        val collectJob = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        vm.updateInputText("Double tap")
        vm.sendMessage()
        vm.sendMessage()
        advanceUntilIdle()
        assertEquals("Rapid duplicate tap must reach controller only once", 1, controller.sentCalls.size)

        gate.complete(Unit)
        advanceUntilIdle()

        // sendInFlight must be released after completion so a new prompt can be sent
        controller.sendGate = null
        vm.updateInputText("Second message")
        vm.sendMessage()
        advanceUntilIdle()
        assertEquals(2, controller.sentCalls.size)
        collectJob.cancel()
    }

    @Test
    fun `sending while generation is busy or model is loading is rejected locally`() = runTest(testDispatcher) {
        val repo = FakeConversationRepository()
        val controller = FakeGenerationController()
        val modelProvider = FakeActiveModelProvider(
            ActiveModelSnapshot(
                residentModel = null,
                preferredModel = model,
                runtimeState = RuntimeState.Initializing("/models/qwen.gguf"),
                activeResidentModelCount = 0
            )
        )
        val vm = createVm(repo = repo, controller = controller, modelProvider = modelProvider)
        val collectJob = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        assertTrue(vm.uiState.value.modelAvailability is AssistantModelAvailability.Loading)
        vm.updateInputText("While loading")
        vm.sendMessage()
        advanceUntilIdle()
        assertTrue(controller.sentCalls.isEmpty())

        // Model becomes ready, but coordinator is actively generating
        modelProvider.state.value = readySnapshot
        controller.state.value = GenerationState.Generating(
            requestId = "r1",
            conversationId = vm.uiState.value.conversationId!!,
            userMessageId = 1L,
            assistantMessageId = 2L,
            content = "Working...",
            modelId = "qwen2_5_1_5b",
            modelDisplayName = "Qwen2.5 1.5B",
            startedAtMillis = 1000L,
            emittedChunkCount = 1
        )
        advanceUntilIdle()

        vm.updateInputText("While busy")
        vm.sendMessage()
        advanceUntilIdle()
        assertTrue("Busy generation must block send locally", controller.sentCalls.isEmpty())
        collectJob.cancel()
    }

    @Test
    fun `cancelled generation preserves partial content and failed generation hides raw exceptions`() = runTest(testDispatcher) {
        val repo = FakeConversationRepository()
        val cId = repo.createConversation("Chat", "qwen2_5_1_5b", "Qwen2.5 1.5B", 1000L)
        repo.insertMessage(ChatMessage(1L, cId, ChatMessageRole.USER, "Hi", ChatMessageStatus.COMPLETED, null, null, null, null, null, null, 1100L))
        repo.insertMessage(ChatMessage(2L, cId, ChatMessageRole.ASSISTANT, "Partial kept", ChatMessageStatus.CANCELLED, "qwen2_5_1_5b", "CANCELLED", "Generation stopped.", null, null, 300L, 1200L))

        val controller = FakeGenerationController()
        val vm = createVm(repo = repo, controller = controller)
        val collectJob = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        controller.state.value = GenerationState.Cancelling(
            requestId = "r1",
            conversationId = cId,
            userMessageId = 1L,
            assistantMessageId = 2L,
            partialContent = "Partial kept",
            modelId = "qwen2_5_1_5b",
            modelDisplayName = "Qwen2.5 1.5B",
            startedAtMillis = 1200L
        )
        advanceUntilIdle()
        assertEquals("Partial kept", vm.uiState.value.messages[1].content)

        controller.state.value = GenerationState.Cancelled(
            requestId = "r1",
            conversationId = cId,
            userMessageId = 1L,
            assistantMessageId = 2L,
            partialContent = "Partial kept",
            modelId = "qwen2_5_1_5b",
            modelDisplayName = "Qwen2.5 1.5B",
            startedAtMillis = 1200L,
            durationMs = 300L
        )
        advanceUntilIdle()
        assertEquals("Partial kept", vm.uiState.value.messages[1].content)
        assertFalse(vm.uiState.value.isGenerating)

        // Controller throwing raw exception must surface safe message only
        controller.state.value = GenerationState.Idle
        controller.throwOnSend = RuntimeException("JNI_SECRET_STACK_TRACE_0xDEADBEEF")
        vm.updateInputText("Trigger exception")
        vm.sendMessage()
        advanceUntilIdle()

        assertEquals("Could not send message. Please try again.", vm.uiState.value.uiError)
        assertFalse(vm.uiState.value.uiError!!.contains("JNI_SECRET"))
        collectJob.cancel()
    }

    @Test
    fun `viewmodel recreation does not restart or cancel an active singleton generation`() = runTest(testDispatcher) {
        val repo = FakeConversationRepository()
        val cId = repo.createConversation("Active", "qwen2_5_1_5b", "Qwen2.5 1.5B", 1000L)
        repo.insertMessage(ChatMessage(1L, cId, ChatMessageRole.USER, "Hi", ChatMessageStatus.COMPLETED, null, null, null, null, null, null, 1100L))
        repo.insertMessage(ChatMessage(2L, cId, ChatMessageRole.ASSISTANT, "", ChatMessageStatus.STREAMING, "qwen2_5_1_5b", null, null, null, null, null, 1200L))

        val sharedController = FakeGenerationController()
        sharedController.state.value = GenerationState.Generating(
            requestId = "live-1",
            conversationId = cId,
            userMessageId = 1L,
            assistantMessageId = 2L,
            content = "Streaming across rotation",
            modelId = "qwen2_5_1_5b",
            modelDisplayName = "Qwen2.5 1.5B",
            startedAtMillis = 1200L,
            emittedChunkCount = 4
        )

        val vm1 = createVm(repo = repo, controller = sharedController)
        val j1 = launch { vm1.uiState.collect {} }
        advanceUntilIdle()
        j1.cancel()

        // Recreated VM attaches to the same singleton controller
        val vm2 = createVm(
            repo = repo,
            controller = sharedController,
            savedStateHandle = SavedStateHandle(mapOf(AssistantViewModel.KEY_CONVERSATION_ID to cId))
        )
        val j2 = launch { vm2.uiState.collect {} }
        advanceUntilIdle()

        assertTrue(sharedController.sentCalls.isEmpty())
        assertEquals(0, sharedController.cancelCalls)
        assertTrue(vm2.uiState.value.isGenerating)
        assertEquals("Streaming across rotation", vm2.uiState.value.messages[1].content)
        assertTrue(vm2.uiState.value.messages[1].isStreamingOverlay)
        j2.cancel()
    }

    @Test
    fun `history search filters by title preview and model case-insensitively and clears cleanly`() = runTest(testDispatcher) {
        val repo = FakeConversationRepository()
        val c1 = repo.createConversation("Kotlin Coroutines", "qwen2_5_1_5b", "Qwen2.5 1.5B", 1000L)
        val c2 = repo.createConversation("Grocery List", "llama_3_2_1b", "Llama 3.2 1B", 2000L)
        repo.insertMessage(ChatMessage(0, c1, ChatMessageRole.USER, "Explain Flow operators", ChatMessageStatus.COMPLETED, null, null, null, null, null, null, 1100L))
        repo.insertMessage(ChatMessage(0, c2, ChatMessageRole.USER, "Buy milk and eggs", ChatMessageStatus.COMPLETED, null, null, null, null, null, null, 2100L))

        val vm = createVm(repo = repo)
        val collectJob = launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.filteredConversations.size)

        // Match title (case-insensitive)
        vm.searchConversations("kotlin")
        advanceUntilIdle()
        assertEquals(listOf(c1), vm.uiState.value.filteredConversations.map { it.id })

        // Match last message preview
        vm.searchConversations("MILK")
        advanceUntilIdle()
        assertEquals(listOf(c2), vm.uiState.value.filteredConversations.map { it.id })

        // Match model display name
        vm.searchConversations("qwen2.5")
        advanceUntilIdle()
        assertEquals(listOf(c1), vm.uiState.value.filteredConversations.map { it.id })

        // Empty search results
        vm.searchConversations("nonexistent-topic-xyz")
        advanceUntilIdle()
        assertTrue(vm.uiState.value.filteredConversations.isEmpty())

        // Clear restores complete ordered history without mutating stored data
        vm.clearHistorySearch()
        advanceUntilIdle()
        assertEquals(listOf(c2, c1), vm.uiState.value.filteredConversations.map { it.id })
        assertEquals("Kotlin Coroutines", repo.getConversation(c1)?.title)
        collectJob.cancel()
    }

    @Test
    fun `rename and pin update history reactively and reject blank titles`() = runTest(testDispatcher) {
        val repo = FakeConversationRepository()
        val c1 = repo.createConversation("Older", "qwen2_5_1_5b", "Qwen2.5 1.5B", 1000L)
        val c2 = repo.createConversation("Newer", "qwen2_5_1_5b", "Qwen2.5 1.5B", 2000L)

        val vm = createVm(repo = repo)
        val collectJob = launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(listOf(c2, c1), vm.uiState.value.conversations.map { it.id })

        // Valid rename trims & collapses whitespace
        vm.renameConversation(c1, "  Renamed   Older  ")
        advanceUntilIdle()
        assertEquals("Renamed Older", repo.getConversation(c1)?.title)

        // Blank rename rejected without overwriting existing title
        vm.renameConversation(c1, "    ")
        advanceUntilIdle()
        assertEquals("Renamed Older", repo.getConversation(c1)?.title)
        assertTrue(vm.uiState.value.uiError != null)

        // Pin moves c1 above c2; unpin restores recency ordering
        vm.toggleConversationPin(c1)
        advanceUntilIdle()
        assertTrue(repo.getConversation(c1)!!.isPinned)
        assertEquals(c1, vm.uiState.value.conversations.first().id)

        vm.toggleConversationPin(c1)
        advanceUntilIdle()
        assertFalse(repo.getConversation(c1)!!.isPinned)
        collectJob.cancel()
    }

    @Test
    fun `deleteConversation handles non-selected selected and last remaining conversation`() = runTest(testDispatcher) {
        val repo = FakeConversationRepository()
        val c1 = repo.createConversation("Chat 1", "qwen2_5_1_5b", "Qwen2.5 1.5B", 1000L)
        val c2 = repo.createConversation("Chat 2", "qwen2_5_1_5b", "Qwen2.5 1.5B", 2000L)

        val vm = createVm(repo = repo)
        val collectJob = launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(c2, vm.uiState.value.conversationId)

        // Delete non-selected c1 -> c2 remains selected
        vm.deleteConversation(c1)
        advanceUntilIdle()
        assertEquals(c2, vm.uiState.value.conversationId)
        assertEquals(listOf(c2), vm.uiState.value.conversations.map { it.id })

        // Delete the last remaining selected conversation c2 -> creates fresh fallback
        vm.deleteConversation(c2)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.conversations.size)
        assertTrue(vm.uiState.value.conversationId != c2)
        collectJob.cancel()
    }

    @Test
    fun `deleteConversation blocks deleting generating conversation but allows deleting others`() = runTest(testDispatcher) {
        val repo = FakeConversationRepository()
        val c1 = repo.createConversation("Other", "qwen2_5_1_5b", "Qwen2.5 1.5B", 1000L)
        val c2 = repo.createConversation("Generating", "qwen2_5_1_5b", "Qwen2.5 1.5B", 2000L)
        val controller = FakeGenerationController()
        controller.state.value = GenerationState.Generating(
            requestId = "r-active",
            conversationId = c2,
            userMessageId = 1L,
            assistantMessageId = 2L,
            content = "Still writing…",
            modelId = "qwen2_5_1_5b",
            modelDisplayName = "Qwen2.5 1.5B",
            startedAtMillis = 2000L,
            emittedChunkCount = 2
        )

        val vm = createVm(repo = repo, controller = controller)
        val collectJob = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        // Attempt to delete actively generating c2 -> blocked safely
        vm.deleteConversation(c2)
        advanceUntilIdle()
        assertTrue(repo.getConversation(c2) != null)
        assertEquals(0, controller.cancelCalls)
        assertEquals("Stop generation before deleting this conversation.", vm.uiState.value.uiError)

        // Deleting unrelated idle c1 succeeds without cancelling c2
        vm.deleteConversation(c1)
        advanceUntilIdle()
        assertTrue(repo.getConversation(c1) == null)
        assertTrue(repo.getConversation(c2) != null)
        assertEquals(0, controller.cancelCalls)
        collectJob.cancel()
    }

    @Test
    fun `clearUiError dismisses failed generation banner until a new failure occurs`() = runTest(testDispatcher) {
        val repo = FakeConversationRepository()
        val cId = repo.createConversation("Chat", "qwen2_5_1_5b", "Qwen2.5 1.5B", 1000L)
        val controller = FakeGenerationController()
        val vm = createVm(repo = repo, controller = controller)
        val collectJob = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        controller.state.value = GenerationState.Failed(
            requestId = "fail-1",
            conversationId = cId,
            userMessageId = 1L,
            assistantMessageId = 2L,
            partialContent = "",
            modelId = "qwen2_5_1_5b",
            modelDisplayName = "Qwen2.5 1.5B",
            error = ConversationError(ConversationErrorCategory.RUNTIME_FAILURE, "ERR", "First error"),
            startedAtMillis = 1000L,
            durationMs = 200L
        )
        advanceUntilIdle()
        assertEquals("First error", vm.uiState.value.uiError)

        vm.clearUiError()
        advanceUntilIdle()
        assertEquals(null, vm.uiState.value.uiError)

        // A new failed request must display its error again
        controller.state.value = GenerationState.Failed(
            requestId = "fail-2",
            conversationId = cId,
            userMessageId = 3L,
            assistantMessageId = 4L,
            partialContent = "",
            modelId = "qwen2_5_1_5b",
            modelDisplayName = "Qwen2.5 1.5B",
            error = ConversationError(ConversationErrorCategory.RUNTIME_FAILURE, "ERR2", "Second error"),
            startedAtMillis = 2000L,
            durationMs = 200L
        )
        advanceUntilIdle()
        assertEquals("Second error", vm.uiState.value.uiError)
        collectJob.cancel()
    }

    @Test
    fun `explicit remember request asks confirmation and saves only after affirmative reply`() = runTest(testDispatcher) {
        val repo = FakeConversationRepository()
        val controller = FakeGenerationController()
        val memRepo = FakePersonalMemoryRepository()
        var now = 1_000L
        val coordinator = MemoryConfirmationCoordinator(
            personalMemoryRepository = memRepo,
            clockMillis = { now },
            idGenerator = { "vm-conf-1" }
        )
        val vm = createVm(repo = repo, controller = controller, confirmationCoordinator = coordinator)
        val collectJob = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        vm.sendMessage("Remember that I prefer concise answers.")
        advanceUntilIdle()

        // Must NOT invoke LLM and must NOT save yet
        assertEquals(0, controller.sentCalls.size)
        assertEquals(0, memRepo.saveExplicitCalls)
        assertTrue(coordinator.state.value is MemoryConfirmationState.AwaitingConfirmation)
        assertTrue(vm.uiState.value.messages.last().content.startsWith("Should I save this memory?"))

        // Unclear reply keeps confirmation pending and does not invoke LLM or save
        vm.sendMessage("maybe")
        advanceUntilIdle()
        assertEquals(0, controller.sentCalls.size)
        assertEquals(0, memRepo.saveExplicitCalls)
        assertTrue(coordinator.state.value is MemoryConfirmationState.AwaitingConfirmation)

        // Affirmative reply saves once and replies with acknowledgement without invoking LLM
        vm.sendMessage("Yes")
        advanceUntilIdle()
        assertEquals(0, controller.sentCalls.size)
        assertEquals(1, memRepo.saveExplicitCalls)
        assertEquals(1, memRepo.savedItems.size)
        assertEquals("I'll remember that.", vm.uiState.value.messages.last().content)

        // Normal chat still routes to LLM afterward
        vm.sendMessage("What is Kotlin?")
        advanceUntilIdle()
        assertEquals(1, controller.sentCalls.size)
        collectJob.cancel()
    }

    @Test
    fun `negative reply and timeout never save pending memory`() = runTest(testDispatcher) {
        val repo = FakeConversationRepository()
        val controller = FakeGenerationController()
        val memRepo = FakePersonalMemoryRepository()
        var now = 10_000L
        val coordinator = MemoryConfirmationCoordinator(
            personalMemoryRepository = memRepo,
            timeoutMillis = 30_000L,
            clockMillis = { now }
        )
        val vm = createVm(repo = repo, controller = controller, confirmationCoordinator = coordinator)
        val collectJob = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        vm.sendMessage("Please remember my project uses Kotlin.")
        advanceUntilIdle()
        vm.sendMessage("Nahi")
        advanceUntilIdle()
        assertEquals(0, memRepo.saveExplicitCalls)
        assertEquals("Okay, I won't save that.", vm.uiState.value.messages.last().content)

        vm.sendMessage("Remember that I live in Pune.")
        advanceUntilIdle()
        now += 30_000L
        vm.sendMessage("Yes")
        advanceUntilIdle()
        assertEquals(0, memRepo.saveExplicitCalls)
        assertEquals("That memory confirmation timed out, so I didn't save it.", vm.uiState.value.messages.last().content)
        assertEquals(0, controller.sentCalls.size)
        collectJob.cancel()
    }

    @Test
    fun `switching or deleting conversation cancels pending confirmation and blocks sensitive data`() = runTest(testDispatcher) {
        val repo = FakeConversationRepository()
        val c1 = repo.createConversation("Chat 1", "qwen2_5_1_5b", "Qwen2.5 1.5B", 1000L)
        val c2 = repo.createConversation("Chat 2", "qwen2_5_1_5b", "Qwen2.5 1.5B", 2000L)
        val memRepo = FakePersonalMemoryRepository()
        val coordinator = MemoryConfirmationCoordinator(
            personalMemoryRepository = memRepo,
            clockMillis = { 5_000L }
        )
        val vm = createVm(
            repo = repo,
            savedStateHandle = SavedStateHandle(mapOf(AssistantViewModel.KEY_CONVERSATION_ID to c1)),
            confirmationCoordinator = coordinator
        )
        val collectJob = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        // Switch cancels confirmation
        vm.sendMessage("Remember that I prefer dark mode.")
        advanceUntilIdle()
        assertTrue(coordinator.state.value is MemoryConfirmationState.AwaitingConfirmation)
        vm.selectConversation(c2)
        advanceUntilIdle()
        assertTrue(coordinator.state.value is MemoryConfirmationState.Cancelled)
        assertEquals(0, memRepo.saveExplicitCalls)

        // Delete cancels confirmation
        vm.sendMessage("Remember that I prefer short replies.")
        advanceUntilIdle()
        assertTrue(coordinator.state.value is MemoryConfirmationState.AwaitingConfirmation)
        vm.deleteConversation(c2)
        advanceUntilIdle()
        assertTrue(coordinator.state.value is MemoryConfirmationState.Cancelled)
        assertEquals(0, memRepo.saveExplicitCalls)

        // Sensitive data never enters confirmation queue
        vm.sendMessage("Remember that my password is SuperSecretValue99")
        advanceUntilIdle()
        assertTrue(coordinator.state.value is MemoryConfirmationState.BlockedSensitive)
        assertEquals(0, memRepo.saveExplicitCalls)
        assertFalse(vm.uiState.value.messages.last().content.contains("SuperSecretValue99"))
        collectJob.cancel()
    }

    @Test
    fun `unrelated normal message during pending confirmation cancels confirmation and continues to chat`() = runTest(testDispatcher) {
        val repo = FakeConversationRepository()
        val controller = FakeGenerationController()
        val memRepo = FakePersonalMemoryRepository()
        val coordinator = MemoryConfirmationCoordinator(
            personalMemoryRepository = memRepo,
            clockMillis = { 5_000L },
            timeoutScope = this
        )
        val vm = createVm(repo = repo, controller = controller, confirmationCoordinator = coordinator)
        val collectJob = launch { vm.uiState.collect {} }
        runCurrent()

        vm.sendMessage("Remember that I prefer concise answers.")
        runCurrent()
        assertTrue(coordinator.state.value is MemoryConfirmationState.AwaitingConfirmation)
        assertEquals(0, controller.sentCalls.size)

        // Unrelated normal chat message must cancel pending confirmation AND still reach the LLM.
        vm.sendMessage("Explain how Kotlin coroutines work in detail")
        runCurrent()

        assertTrue(coordinator.state.value is MemoryConfirmationState.Cancelled)
        assertEquals(0, memRepo.saveExplicitCalls)
        assertEquals(1, controller.sentCalls.size)
        assertEquals("Explain how Kotlin coroutines work in detail", controller.sentCalls.single().second)
        collectJob.cancel()
    }
}
