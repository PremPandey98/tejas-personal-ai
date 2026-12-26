package com.prem.tejas.domain.conversation

import com.prem.tejas.ai.modelmanager.domain.model.ActiveModelSnapshot
import com.prem.tejas.ai.modelmanager.domain.model.ChecksumProvenance
import com.prem.tejas.ai.modelmanager.domain.model.InstalledModelRecord
import com.prem.tejas.ai.modelmanager.domain.model.InstalledSourceType
import com.prem.tejas.ai.modelmanager.domain.model.ModelCompatibilityStatus
import com.prem.tejas.ai.modelmanager.domain.model.ModelFormat
import com.prem.tejas.ai.modelmanager.domain.model.ModelVerificationStatus
import com.prem.tejas.ai.modelmanager.domain.runtime.ActiveModelProvider
import com.prem.tejas.ai.runtime.AiRuntimeException
import com.prem.tejas.ai.runtime.FinishReason
import com.prem.tejas.ai.runtime.GenerationRequest
import com.prem.tejas.ai.runtime.InferenceMetrics
import com.prem.tejas.ai.runtime.LoadedModelInfo
import com.prem.tejas.ai.runtime.LocalModelRuntime
import com.prem.tejas.ai.runtime.RuntimeConfiguration
import com.prem.tejas.ai.runtime.RuntimeError
import com.prem.tejas.ai.runtime.RuntimeErrorCode
import com.prem.tejas.ai.runtime.RuntimeInitResult
import com.prem.tejas.ai.runtime.RuntimeState
import com.prem.tejas.ai.runtime.Token
import com.prem.tejas.domain.model.ChatMessage
import com.prem.tejas.domain.model.ChatMessageRole
import com.prem.tejas.domain.model.ChatMessageStatus
import com.prem.tejas.domain.model.Conversation
import com.prem.tejas.domain.model.ConversationSummary
import com.prem.tejas.domain.model.ConversationTurnPair
import com.prem.tejas.domain.model.ResolvedAssistantConfig
import com.prem.tejas.domain.preferences.AppPreferencesProvider
import com.prem.tejas.domain.preferences.AssistantPreferencesResolver
import com.prem.tejas.domain.repository.ConversationRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConversationStreamingCoordinatorTest {

    private class FakeRuntime(
        initialState: RuntimeState,
        private val streamProvider: (GenerationRequest) -> Flow<Token>
    ) : LocalModelRuntime {
        val state = MutableStateFlow(initialState)
        override val runtimeState: StateFlow<RuntimeState> = state.asStateFlow()
        var lastRequest: GenerationRequest? = null
        var cancelCalls = 0
        var metrics: InferenceMetrics? = null

        override suspend fun initialize(modelPath: String, configuration: RuntimeConfiguration): RuntimeInitResult =
            error("Unused in coordinator tests")

        override fun generate(request: GenerationRequest): Flow<Token> {
            lastRequest = request
            return streamProvider(request)
        }

        override suspend fun cancel() {
            cancelCalls++
        }

        override fun getRuntimeState(): RuntimeState = state.value
        override fun getInferenceMetrics(): InferenceMetrics? = metrics
        override fun close() {
            state.value = RuntimeState.Closed
        }
    }

    private class FakeActiveModelProvider(snapshot: ActiveModelSnapshot) : ActiveModelProvider {
        val flow = MutableStateFlow(snapshot)
        override val activeModelSnapshot: StateFlow<ActiveModelSnapshot> = flow.asStateFlow()
    }

    private class FakeConversationRepository : ConversationRepository {
        var nextMsgId = 1L
        val messages = linkedMapOf<Long, ChatMessage>()
        var streamingFlushCount = 0
        val flushedContents = mutableListOf<String>()
        var turnPairCallCount = 0
        var failFinalize = false
        var conversations = linkedMapOf<Long, Conversation>()

        override fun observeConversationSummaries(): Flow<List<ConversationSummary>> = MutableStateFlow(emptyList())
        override fun observeConversation(id: Long): Flow<Conversation?> = MutableStateFlow(conversations[id])
        override suspend fun getConversation(id: Long): Conversation? = conversations[id]
        override suspend fun createConversation(title: String, modelId: String?, modelDisplayName: String?, createdAtMillis: Long): Long = 1L
        override suspend fun renameConversation(id: Long, title: String, updatedAtMillis: Long) = Unit
        override suspend fun setPinned(id: Long, isPinned: Boolean, updatedAtMillis: Long) = Unit
        override suspend fun updateModelSnapshot(id: Long, modelId: String?, modelDisplayName: String?, updatedAtMillis: Long) = Unit
        override suspend fun touchUpdatedAt(id: Long, updatedAtMillis: Long) = Unit
        override suspend fun deleteConversation(id: Long): Int = 0
        override fun observeMessages(conversationId: Long): Flow<List<ChatMessage>> = MutableStateFlow(messages.values.toList())
        override suspend fun getMessages(conversationId: Long): List<ChatMessage> =
            messages.values.filter { it.conversationId == conversationId }

        override suspend fun insertMessage(message: ChatMessage): Long {
            val id = nextMsgId++
            messages[id] = message.copy(id = id)
            return id
        }

        override suspend fun updateStreamingContent(messageId: Long, content: String): Int {
            val existing = messages[messageId] ?: return 0
            if (existing.status != ChatMessageStatus.STREAMING) return 0
            streamingFlushCount++
            flushedContents.add(content)
            messages[messageId] = existing.copy(content = content)
            return 1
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
        ): Int {
            if (failFinalize) throw IllegalStateException("Disk full")
            val existing = messages[messageId] ?: return 0
            messages[messageId] = existing.copy(
                content = content,
                status = status,
                errorCode = errorCode,
                errorMessage = errorMessage,
                promptTokens = promptTokens,
                generatedTokens = generatedTokens,
                durationMs = durationMs
            )
            return 1
        }

        override suspend fun recoverInterruptedMessages(errorCode: String, errorMessage: String): Int {
            var count = 0
            messages.entries.forEach { (id, msg) ->
                if (msg.status == ChatMessageStatus.STREAMING) {
                    count++
                    messages[id] = msg.copy(
                        status = ChatMessageStatus.INTERRUPTED,
                        errorCode = errorCode,
                        errorMessage = errorMessage
                    )
                }
            }
            return count
        }

        override suspend fun createTurnPair(
            conversationId: Long,
            userContent: String,
            modelId: String?,
            modelDisplayName: String?,
            nowMillis: Long
        ): ConversationTurnPair {
            turnPairCallCount++
            val userId = nextMsgId++
            val userMsg = ChatMessage(
                id = userId,
                conversationId = conversationId,
                role = ChatMessageRole.USER,
                content = userContent,
                status = ChatMessageStatus.COMPLETED,
                modelId = null,
                errorCode = null,
                errorMessage = null,
                promptTokens = null,
                generatedTokens = null,
                durationMs = null,
                createdAtMillis = nowMillis
            )
            val assistantId = nextMsgId++
            val assistantMsg = ChatMessage(
                id = assistantId,
                conversationId = conversationId,
                role = ChatMessageRole.ASSISTANT,
                content = "",
                status = ChatMessageStatus.STREAMING,
                modelId = modelId,
                errorCode = null,
                errorMessage = null,
                promptTokens = null,
                generatedTokens = null,
                durationMs = null,
                createdAtMillis = nowMillis
            )
            messages[userId] = userMsg
            messages[assistantId] = assistantMsg
            return ConversationTurnPair(userMsg, assistantMsg)
        }
    }

    private val defaultModel = InstalledModelRecord(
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
        recommendedContextLength = 4096, // Intentionally different from loaded contextLength (2048)
        recommendedThreads = 4,
        expectedPeakRamBytes = 2_000_000_000L
    )

    private fun loadedInfo(path: String = "/models/qwen.gguf", contextLength: Int = 2048) = LoadedModelInfo(
        modelPath = path,
        fileSizeBytes = 1_000_000_000L,
        ggufVersion = 3,
        tensorCount = 100L,
        contextLength = contextLength,
        threadCount = 4,
        vocabSize = 151936,
        trainedContextLength = 32768,
        hasChatTemplate = true,
        kleidiAiEnabled = true,
        loadDurationMs = 500.0
    )

    private val fakePrefs = object : AppPreferencesProvider {
        private val config = MutableStateFlow(AssistantPreferencesResolver.resolve(null))
        override fun observeResolvedConfig(): Flow<ResolvedAssistantConfig> = config
        override suspend fun getResolvedConfig(): ResolvedAssistantConfig = config.value
    }

    private fun createCoordinator(
        runtime: LocalModelRuntime,
        modelProvider: ActiveModelProvider,
        repo: ConversationRepository,
        dispatcher: kotlinx.coroutines.CoroutineDispatcher,
        policy: StreamingPersistencePolicy = StreamingPersistencePolicy(),
        clock: () -> Long = { 1000L },
        reqId: () -> String = { "req-1" }
    ) = ConversationStreamingCoordinator(
        localModelRuntime = runtime,
        activeModelProvider = modelProvider,
        conversationRepository = repo,
        createTurnPairUseCase = CreateTurnPairUseCase(repo),
        finalizeMessageUseCase = FinalizeMessageUseCase(repo),
        recoverInterruptedMessagesUseCase = RecoverInterruptedMessagesUseCase(repo),
        requestPreparer = GenerationRequestPreparer(fakePrefs, SystemPromptBuilder()),
        ioDispatcher = dispatcher,
        persistencePolicy = policy,
        clockMillis = clock,
        requestIdGenerator = reqId
    )

    private fun readySnapshot(model: InstalledModelRecord = defaultModel, info: LoadedModelInfo = loadedInfo()) =
        ActiveModelSnapshot(
            residentModel = model,
            preferredModel = model,
            runtimeState = RuntimeState.Ready(info),
            activeResidentModelCount = 1
        )

    @Test
    fun sendMessage_streamsTokensFinalizesCompletedAndPersistsMetrics() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        var now = 1000L
        val info = loadedInfo(contextLength = 2048)
        val runtime = FakeRuntime(RuntimeState.Ready(info)) {
            flow {
                emit(Token("Hello", 1, 0, false))
                emit(Token(" ", 2, 1, false))
                emit(Token("TEJAS!", 3, 2, false))
                emit(Token("", -1, 3, true, FinishReason.EOS))
            }
        }.also {
            it.metrics = InferenceMetrics(
                modelPath = info.modelPath,
                requestId = "req-1",
                modelLoadDurationMs = 100.0,
                contextInitDurationMs = 50.0,
                timeToFirstTokenMs = 80.0,
                promptTokenCount = 42,
                generatedTokenCount = 3,
                promptEvalDurationMs = 60.0,
                generationDurationMs = 200.0,
                totalDurationMs = 260.0,
                promptProcessingSpeedTokPerSec = 700.0,
                generationSpeedTokPerSec = 10.0,
                peakRssBytes = null,
                currentRssBytes = null,
                availableSystemMemoryBytesAfter = null,
                finishReason = FinishReason.EOS
            )
        }
        val repo = FakeConversationRepository()
        val coordinator = createCoordinator(
            runtime,
            FakeActiveModelProvider(readySnapshot(info = info)),
            repo,
            dispatcher,
            clock = { now },
            reqId = { "req-1" }
        )

        val outcome = coordinator.sendMessage(conversationId = 1L, userText = "  Hi  ")
        assertTrue(outcome is SendMessageOutcome.Accepted)
        val accepted = outcome as SendMessageOutcome.Accepted
        now = 1500L
        advanceUntilIdle()
        assertEquals("req-1", runtime.lastRequest?.requestId)

        val state = coordinator.generationState.value
        assertTrue(state is GenerationState.Completed)
        val completed = state as GenerationState.Completed
        assertEquals("Hello TEJAS!", completed.content)
        assertEquals(42, completed.promptTokens)
        assertEquals(3, completed.generatedTokens)
        assertEquals(500L, completed.durationMs)

        val assistant = repo.messages[accepted.assistantMessageId]!!
        assertEquals(ChatMessageStatus.COMPLETED, assistant.status)
        assertEquals("Hello TEJAS!", assistant.content)
        assertEquals("qwen2_5_1_5b", assistant.modelId)
        assertEquals(42, assistant.promptTokens)
        assertEquals(3, assistant.generatedTokens)
    }

    @Test
    fun preflight_rejectsBlankMissingModelNotReadyMismatchAndTooLargeBeforeDbWrites() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repo = FakeConversationRepository()

        // Blank
        val coordBlank = createCoordinator(
            FakeRuntime(RuntimeState.Ready(loadedInfo())) { flow {} },
            FakeActiveModelProvider(readySnapshot()),
            repo,
            dispatcher
        )
        assertEquals(
            ConversationErrorCategory.BLANK_INPUT,
            (coordBlank.sendMessage(1L, "   ") as SendMessageOutcome.Rejected).error.category
        )

        // No active model
        val coordNoModel = createCoordinator(
            FakeRuntime(RuntimeState.Uninitialized) { flow {} },
            FakeActiveModelProvider(ActiveModelSnapshot()),
            repo,
            dispatcher
        )
        assertEquals(
            ConversationErrorCategory.NO_ACTIVE_MODEL,
            (coordNoModel.sendMessage(1L, "Hi") as SendMessageOutcome.Rejected).error.category
        )

        // Runtime not ready (initializing)
        val coordInit = createCoordinator(
            FakeRuntime(RuntimeState.Initializing("/models/qwen.gguf")) { flow {} },
            FakeActiveModelProvider(readySnapshot()),
            repo,
            dispatcher
        )
        assertEquals(
            ConversationErrorCategory.RUNTIME_NOT_READY,
            (coordInit.sendMessage(1L, "Hi") as SendMessageOutcome.Rejected).error.category
        )

        // Model path mismatch
        val coordMismatch = createCoordinator(
            FakeRuntime(RuntimeState.Ready(loadedInfo(path = "/models/other.gguf"))) { flow {} },
            FakeActiveModelProvider(readySnapshot(info = loadedInfo(path = "/models/qwen.gguf"))),
            repo,
            dispatcher
        )
        assertEquals(
            ConversationErrorCategory.MODEL_MISMATCH,
            (coordMismatch.sendMessage(1L, "Hi") as SendMessageOutcome.Rejected).error.category
        )

        // Too large for loaded context (even though catalog recommends 4096)
        val coordTooLarge = createCoordinator(
            FakeRuntime(RuntimeState.Ready(loadedInfo(contextLength = 256))) { flow {} },
            FakeActiveModelProvider(readySnapshot(info = loadedInfo(contextLength = 256))),
            repo,
            dispatcher
        )
        val tooLargeRes = coordTooLarge.sendMessage(1L, "word ".repeat(300), reservedOutputTokens = 128)
        assertEquals(
            ConversationErrorCategory.CONTEXT_TOO_LARGE,
            (tooLargeRes as SendMessageOutcome.Rejected).error.category
        )

        assertEquals("No turn pairs may be created on preflight rejection", 0, repo.turnPairCallCount)
    }

    @Test
    fun singleFlight_rejectsConcurrentSendAndAllowsNextAfterCompletion() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val gate = CompletableDeferred<Unit>()
        var seq = 0
        val runtime = FakeRuntime(RuntimeState.Ready(loadedInfo())) {
            flow {
                gate.await()
                emit(Token("Done", 1, 0, false))
                emit(Token("", -1, 1, true, FinishReason.EOS))
            }
        }
        val repo = FakeConversationRepository()
        val coordinator = createCoordinator(
            runtime,
            FakeActiveModelProvider(readySnapshot()),
            repo,
            dispatcher,
            reqId = { "req-${++seq}" }
        )

        val first = coordinator.sendMessage(1L, "First")
        assertTrue(first is SendMessageOutcome.Accepted)

        val second = coordinator.sendMessage(1L, "Second while busy")
        assertTrue(second is SendMessageOutcome.Rejected)
        assertEquals(ConversationErrorCategory.RUNTIME_BUSY, (second as SendMessageOutcome.Rejected).error.category)
        assertEquals(1, repo.turnPairCallCount)

        gate.complete(Unit)
        advanceUntilIdle()

        val third = coordinator.sendMessage(1L, "After completion")
        assertTrue(third is SendMessageOutcome.Accepted)
        assertEquals(2, repo.turnPairCallCount)
    }

    @Test
    fun cancelActiveGeneration_preservesPartialOutputAndIgnoresLateTokens() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val stream = MutableSharedFlow<Token>()
        val runtime = FakeRuntime(RuntimeState.Ready(loadedInfo())) { stream }
        val repo = FakeConversationRepository()
        val coordinator = createCoordinator(
            runtime,
            FakeActiveModelProvider(readySnapshot()),
            repo,
            dispatcher
        )

        val accepted = coordinator.sendMessage(1L, "Write a poem") as SendMessageOutcome.Accepted
        advanceUntilIdle()

        stream.emit(Token("Roses ", 1, 0, false))
        stream.emit(Token("are ", 2, 1, false))
        advanceUntilIdle()

        coordinator.cancelActiveGeneration()
        coordinator.cancelActiveGeneration() // idempotent
        stream.emit(Token("red", 3, 2, false)) // late token must not mutate cancelled content
        advanceUntilIdle()

        assertTrue(coordinator.generationState.value is GenerationState.Cancelled)
        val assistant = repo.messages[accepted.assistantMessageId]!!
        assertEquals(ChatMessageStatus.CANCELLED, assistant.status)
        assertEquals("Roses are ", assistant.content)
        assertEquals(ChatMessageStatus.COMPLETED, repo.messages[accepted.userMessageId]!!.status)
        assertTrue(runtime.cancelCalls >= 1)
    }

    @Test
    fun failures_runtimeExceptionUnexpectedEndAndPersistenceFailureAreHandledSafely() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)

        // 1. Runtime exception preserves partial output
        val repo1 = FakeConversationRepository()
        val rt1 = FakeRuntime(RuntimeState.Ready(loadedInfo())) {
            flow {
                emit(Token("Part ", 1, 0, false))
                throw AiRuntimeException(RuntimeError(RuntimeErrorCode.RUNTIME_CLOSED, "closed"))
            }
        }
        val c1 = createCoordinator(rt1, FakeActiveModelProvider(readySnapshot()), repo1, dispatcher)
        val a1 = c1.sendMessage(1L, "Hi") as SendMessageOutcome.Accepted
        advanceUntilIdle()
        assertEquals(ConversationErrorCategory.MODEL_UNLOADED, (c1.generationState.value as GenerationState.Failed).error.category)
        assertEquals(ChatMessageStatus.ERROR, repo1.messages[a1.assistantMessageId]!!.status)
        assertEquals("Part ", repo1.messages[a1.assistantMessageId]!!.content)

        // 2. Unexpected stream termination without isFinal = true
        val repo2 = FakeConversationRepository()
        val rt2 = FakeRuntime(RuntimeState.Ready(loadedInfo())) {
            flow {
                emit(Token("Halfway", 1, 0, false))
            }
        }
        val c2 = createCoordinator(rt2, FakeActiveModelProvider(readySnapshot()), repo2, dispatcher)
        val a2 = c2.sendMessage(1L, "Hi") as SendMessageOutcome.Accepted
        advanceUntilIdle()
        assertEquals(ConversationErrorCategory.UNEXPECTED_STREAM_END, (c2.generationState.value as GenerationState.Failed).error.category)
        assertEquals(ChatMessageStatus.ERROR, repo2.messages[a2.assistantMessageId]!!.status)
        assertEquals("Halfway", repo2.messages[a2.assistantMessageId]!!.content)

        // 3. Final persistence failure leaves row STREAMING for startup recovery
        val repo3 = FakeConversationRepository().apply { failFinalize = true }
        val rt3 = FakeRuntime(RuntimeState.Ready(loadedInfo())) {
            flow {
                emit(Token("Complete", 1, 0, false))
                emit(Token("", -1, 1, true, FinishReason.EOS))
            }
        }
        val c3 = createCoordinator(rt3, FakeActiveModelProvider(readySnapshot()), repo3, dispatcher)
        val a3 = c3.sendMessage(1L, "Hi") as SendMessageOutcome.Accepted
        advanceUntilIdle()
        assertEquals(ConversationErrorCategory.PERSISTENCE_FAILURE, (c3.generationState.value as GenerationState.Failed).error.category)
        assertEquals(ChatMessageStatus.STREAMING, repo3.messages[a3.assistantMessageId]!!.status)
    }

    @Test
    fun throttledPersistence_flushesByTokenThresholdAndTimeThreshold() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        var now = 1000L
        val runtime = FakeRuntime(RuntimeState.Ready(loadedInfo())) {
            flow {
                repeat(12) { i -> emit(Token("t$i ", i, i, false)) } // hits 12-token threshold
                now += 300L
                emit(Token("last", 12, 12, false)) // hits 250ms time threshold
                emit(Token("", -1, 13, true, FinishReason.EOS))
            }
        }
        val repo = FakeConversationRepository()
        val coordinator = createCoordinator(
            runtime,
            FakeActiveModelProvider(readySnapshot()),
            repo,
            dispatcher,
            policy = StreamingPersistencePolicy(flushIntervalMillis = 250L, flushTokenThreshold = 12),
            clock = { now }
        )

        val accepted = coordinator.sendMessage(1L, "Count") as SendMessageOutcome.Accepted
        advanceUntilIdle()

        assertEquals(2, repo.streamingFlushCount)
        assertTrue(repo.messages[accepted.assistantMessageId]!!.content.endsWith("last"))
        assertEquals(ChatMessageStatus.COMPLETED, repo.messages[accepted.assistantMessageId]!!.status)
    }

    @Test
    fun recoverInterruptedMessages_isIdempotentAndPreservesOtherStatuses() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repo = FakeConversationRepository()
        val idDone = repo.insertMessage(
            ChatMessage(0, 1, ChatMessageRole.ASSISTANT, "Done", ChatMessageStatus.COMPLETED, "m1", null, null, null, null, null, 1)
        )
        val idCancel = repo.insertMessage(
            ChatMessage(0, 1, ChatMessageRole.ASSISTANT, "Stop", ChatMessageStatus.CANCELLED, "m1", null, null, null, null, null, 2)
        )
        val idStale = repo.insertMessage(
            ChatMessage(0, 1, ChatMessageRole.ASSISTANT, "Partial...", ChatMessageStatus.STREAMING, "m1", null, null, null, null, null, 3)
        )

        val coordinator = createCoordinator(
            FakeRuntime(RuntimeState.Ready(loadedInfo())) { flow {} },
            FakeActiveModelProvider(readySnapshot()),
            repo,
            dispatcher
        )

        assertEquals(1, coordinator.recoverInterruptedMessages())
        assertEquals(0, coordinator.recoverInterruptedMessages()) // idempotent
        assertEquals(ChatMessageStatus.COMPLETED, repo.messages[idDone]!!.status)
        assertEquals(ChatMessageStatus.CANCELLED, repo.messages[idCancel]!!.status)
        assertEquals(ChatMessageStatus.INTERRUPTED, repo.messages[idStale]!!.status)
        assertEquals("Partial...", repo.messages[idStale]!!.content)
    }

    @Test
    fun repetitionLoop_cancelsRuntimePersistsInterruptedAndAllowsNextRequest() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        var callCount = 0
        val loopPhrase = "Kya hai, apni guru ki kya hai? "
        val runtime = FakeRuntime(RuntimeState.Ready(loadedInfo())) {
            callCount++
            if (callCount == 1) {
                flow {
                    emit(Token("Intro. ", 0, 0, false))
                    repeat(6) { idx ->
                        emit(Token(loopPhrase, idx + 1, idx + 1, false))
                    }
                    emit(Token("", -1, 7, true, FinishReason.MAX_TOKENS))
                }
            } else {
                flow {
                    emit(Token("Fresh answer.", 1, 0, false))
                    emit(Token("", -1, 1, true, FinishReason.EOS))
                }
            }
        }
        val repo = FakeConversationRepository()
        val coordinator = createCoordinator(
            runtime,
            FakeActiveModelProvider(readySnapshot()),
            repo,
            dispatcher
        )

        val first = coordinator.sendMessage(1L, "Loop test") as SendMessageOutcome.Accepted
        advanceUntilIdle()

        val saved = repo.messages[first.assistantMessageId]!!
        assertEquals(1, runtime.cancelCalls)
        assertEquals(ChatMessageStatus.INTERRUPTED, saved.status)
        assertEquals("REPETITION_LOOP_DETECTED", saved.errorCode)
        assertEquals("Intro. Kya hai, apni guru ki kya hai?", saved.content)
        val failed = coordinator.generationState.value as GenerationState.Failed
        assertEquals(ConversationErrorCategory.REPETITION_LOOP, failed.error.category)

        // Slot must be released so a subsequent generation runs cleanly.
        val second = coordinator.sendMessage(1L, "Next question") as SendMessageOutcome.Accepted
        advanceUntilIdle()
        assertEquals(ChatMessageStatus.COMPLETED, repo.messages[second.assistantMessageId]!!.status)
        assertEquals("Fresh answer.", repo.messages[second.assistantMessageId]!!.content)
    }
}

