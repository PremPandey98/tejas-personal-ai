package com.prem.tejas.domain.conversation

import com.prem.tejas.ai.modelmanager.domain.runtime.ActiveModelProvider
import com.prem.tejas.ai.runtime.AiRuntimeException
import com.prem.tejas.ai.runtime.FinishReason
import com.prem.tejas.ai.runtime.GenerationRequest
import com.prem.tejas.ai.runtime.LocalModelRuntime
import com.prem.tejas.ai.runtime.RuntimeConfiguration
import com.prem.tejas.ai.runtime.RuntimeErrorCode
import com.prem.tejas.ai.runtime.RuntimeState
import com.prem.tejas.core.common.IoDispatcher
import com.prem.tejas.domain.knowledge.KnowledgeCitation
import com.prem.tejas.domain.memory.MemoryExtractionCoordinator
import com.prem.tejas.domain.model.ChatMessageRole
import com.prem.tejas.domain.model.ChatMessageStatus
import com.prem.tejas.domain.repository.ConversationRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single-flight coordinator connecting Room conversation storage, personalization prompt/context
 * preparation, [ActiveModelProvider], and [LocalModelRuntime] streaming generation.
 *
 * Lifecycle guarantees:
 * - Application-scoped (`@Singleton`), zero `Activity`/`View`/UI references, no `GlobalScope`.
 * - Enforces at most one active generation across the entire app via [stateMutex].
 * - Validates active model + **actual loaded runtime contextLength** before creating a DB turn pair.
 * - Throttles Room streaming writes (`flushIntervalMillis` / `flushTokenThreshold`).
 * - Finalizes every assistant message exactly once and always releases its active slot in `finally`.
 */
@Singleton
class ConversationStreamingCoordinator internal constructor(
    private val localModelRuntime: LocalModelRuntime,
    private val activeModelProvider: ActiveModelProvider,
    private val conversationRepository: ConversationRepository,
    private val createTurnPairUseCase: CreateTurnPairUseCase,
    private val finalizeMessageUseCase: FinalizeMessageUseCase,
    private val recoverInterruptedMessagesUseCase: RecoverInterruptedMessagesUseCase,
    private val requestPreparer: GenerationRequestPreparer,
    private val ioDispatcher: CoroutineDispatcher,
    private val persistencePolicy: StreamingPersistencePolicy = StreamingPersistencePolicy(),
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val requestIdGenerator: () -> String = { UUID.randomUUID().toString() },
    private val repetitionLoopDetector: RepetitionLoopDetector = RepetitionLoopDetector(),
    private val memoryExtractionCoordinator: MemoryExtractionCoordinator? = null
) : ConversationGenerationController {

    @Inject
    constructor(
        localModelRuntime: LocalModelRuntime,
        activeModelProvider: ActiveModelProvider,
        conversationRepository: ConversationRepository,
        createTurnPairUseCase: CreateTurnPairUseCase,
        finalizeMessageUseCase: FinalizeMessageUseCase,
        recoverInterruptedMessagesUseCase: RecoverInterruptedMessagesUseCase,
        requestPreparer: GenerationRequestPreparer,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
        memoryExtractionCoordinator: MemoryExtractionCoordinator
    ) : this(
        localModelRuntime = localModelRuntime,
        activeModelProvider = activeModelProvider,
        conversationRepository = conversationRepository,
        createTurnPairUseCase = createTurnPairUseCase,
        finalizeMessageUseCase = finalizeMessageUseCase,
        recoverInterruptedMessagesUseCase = recoverInterruptedMessagesUseCase,
        requestPreparer = requestPreparer,
        ioDispatcher = ioDispatcher,
        persistencePolicy = StreamingPersistencePolicy(),
        memoryExtractionCoordinator = memoryExtractionCoordinator
    )

    private val coordinatorScope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val stateMutex = Mutex()

    private val _generationState = MutableStateFlow<GenerationState>(GenerationState.Idle)
    override val generationState: StateFlow<GenerationState> = _generationState.asStateFlow()

    private val _citationsByMessageId = MutableStateFlow<Map<Long, List<KnowledgeCitation>>>(emptyMap())
    override val citationsByMessageId: StateFlow<Map<Long, List<KnowledgeCitation>>> =
        _citationsByMessageId.asStateFlow()

    private var activeSlot: ActiveGenerationSlot? = null

    private data class ActiveGenerationSlot(
        val requestId: String,
        val conversationId: Long,
        val modelId: String,
        val modelDisplayName: String,
        val startedAtMillis: Long,
        val userText: String = "",
        var userMessageId: Long? = null,
        var assistantMessageId: Long? = null,
        val buffer: StringBuilder = StringBuilder(),
        val cancelled: AtomicBoolean = AtomicBoolean(false),
        val finalized: AtomicBoolean = AtomicBoolean(false),
        var job: Job? = null
    )

    /**
     * Validates input, active model, and actual loaded runtime context window, then atomically
     * creates the turn pair and starts background streaming generation.
     *
     * Rejects immediately (with zero DB writes) if another generation is active or preflight fails.
     */
    override suspend fun sendMessage(
        conversationId: Long,
        userText: String,
        reservedOutputTokens: Int
    ): SendMessageOutcome {
        if (conversationId <= 0L) {
            return SendMessageOutcome.Rejected(
                ConversationError(
                    category = ConversationErrorCategory.BLANK_INPUT,
                    code = "INVALID_CONVERSATION",
                    message = "Invalid conversation."
                )
            )
        }

        val trimmedPrompt = userText.trim()
        if (trimmedPrompt.isEmpty()) {
            return SendMessageOutcome.Rejected(
                ConversationError(
                    category = ConversationErrorCategory.BLANK_INPUT,
                    code = "BLANK_INPUT",
                    message = "Message cannot be empty."
                )
            )
        }

        val requestId = requestIdGenerator()
        val startedAt = clockMillis()

        // Step 1: Acquire single-flight slot and perform model/runtime preflight checks.
        val slot: ActiveGenerationSlot = stateMutex.withLock {
            if (activeSlot != null) {
                return SendMessageOutcome.Rejected(
                    ConversationError(
                        category = ConversationErrorCategory.RUNTIME_BUSY,
                        code = "RUNTIME_BUSY",
                        message = "Wait for the current response to finish or stop it first."
                    )
                )
            }

            val snapshot = activeModelProvider.activeModelSnapshot.value
            val residentModel = snapshot.residentModel
            val runtimeState = localModelRuntime.getRuntimeState()
            val snapshotRuntimeState = snapshot.runtimeState

            if (residentModel == null) {
                val category = if (runtimeState is RuntimeState.Initializing) {
                    ConversationErrorCategory.RUNTIME_NOT_READY
                } else {
                    ConversationErrorCategory.NO_ACTIVE_MODEL
                }
                return SendMessageOutcome.Rejected(
                    ConversationError(
                        category = category,
                        code = category.name,
                        message = if (category == ConversationErrorCategory.RUNTIME_NOT_READY) {
                            "Local AI model is still loading. Please wait."
                        } else {
                            "Load a local AI model before sending a message."
                        }
                    )
                )
            }

            when (runtimeState) {
                is RuntimeState.Generating,
                is RuntimeState.Cancelling -> return SendMessageOutcome.Rejected(
                    ConversationError(
                        category = ConversationErrorCategory.RUNTIME_BUSY,
                        code = "RUNTIME_BUSY",
                        message = "The local AI runtime is currently busy."
                    )
                )
                is RuntimeState.Initializing -> return SendMessageOutcome.Rejected(
                    ConversationError(
                        category = ConversationErrorCategory.RUNTIME_NOT_READY,
                        code = "MODEL_INITIALIZING",
                        message = "Local AI model is still loading. Please wait."
                    )
                )
                is RuntimeState.Closed -> return SendMessageOutcome.Rejected(
                    ConversationError(
                        category = ConversationErrorCategory.MODEL_UNLOADED,
                        code = "RUNTIME_CLOSED",
                        message = "The active model is unloaded. Load a model to continue."
                    )
                )
                is RuntimeState.Uninitialized,
                is RuntimeState.Error -> return SendMessageOutcome.Rejected(
                    ConversationError(
                        category = ConversationErrorCategory.RUNTIME_NOT_READY,
                        code = "RUNTIME_NOT_READY",
                        message = "The local AI runtime is not ready yet."
                    )
                )
                is RuntimeState.Ready -> Unit
            }

            // Ensure ActiveModelProvider snapshot and LocalModelRuntime agree on the loaded model.
            if (snapshotRuntimeState !is RuntimeState.Ready ||
                snapshotRuntimeState.modelInfo.modelPath != runtimeState.modelInfo.modelPath
            ) {
                return SendMessageOutcome.Rejected(
                    ConversationError(
                        category = ConversationErrorCategory.MODEL_MISMATCH,
                        code = "MODEL_STATE_MISMATCH",
                        message = "Active model state is still updating. Please try again."
                    )
                )
            }

            // Use the ACTUAL loaded native context length — never assume catalog max context.
            val loadedContextLength = runtimeState.modelInfo.contextLength
            if (loadedContextLength < RuntimeConfiguration.MIN_CONTEXT_LENGTH ||
                loadedContextLength > RuntimeConfiguration.MAX_CONTEXT_LENGTH
            ) {
                return SendMessageOutcome.Rejected(
                    ConversationError(
                        category = ConversationErrorCategory.CONTEXT_CONFIG_UNAVAILABLE,
                        code = "CONTEXT_CONFIG_UNAVAILABLE",
                        message = "Active model context configuration is unavailable."
                    )
                )
            }

            if (reservedOutputTokens <= 0 || reservedOutputTokens >= loadedContextLength) {
                return SendMessageOutcome.Rejected(
                    ConversationError(
                        category = ConversationErrorCategory.CONTEXT_CONFIG_UNAVAILABLE,
                        code = "INVALID_OUTPUT_RESERVATION",
                        message = "Configured output length does not fit the active model context window."
                    )
                )
            }

            val created = ActiveGenerationSlot(
                requestId = requestId,
                conversationId = conversationId,
                modelId = residentModel.modelId,
                modelDisplayName = residentModel.displayName,
                startedAtMillis = startedAt,
                userText = trimmedPrompt
            )
            activeSlot = created
            _generationState.value = GenerationState.Preparing(
                requestId = requestId,
                conversationId = conversationId,
                modelId = residentModel.modelId,
                modelDisplayName = residentModel.displayName,
                startedAtMillis = startedAt
            )
            created
        }

        // Step 2: Load history, prepare fresh personalized bounded context, then create turn pair.
        val preparedRequest: GenerationRequest
        val preparedCitations: List<KnowledgeCitation>
        val turnPairIds: Pair<Long, Long>
        try {
            val loadedState = localModelRuntime.getRuntimeState() as? RuntimeState.Ready
                ?: return failPreparation(
                    slot,
                    ConversationError(
                        category = ConversationErrorCategory.MODEL_UNLOADED,
                        code = "MODEL_UNLOADED",
                        message = "The active model changed before generation started."
                    )
                )

            val history = conversationRepository.getMessages(conversationId)
            val prepared = requestPreparer.prepare(
                persistedHistory = history,
                latestUserPrompt = trimmedPrompt,
                contextWindowTokens = loadedState.modelInfo.contextLength,
                reservedOutputTokens = reservedOutputTokens,
                requestId = requestId
            )

            when (prepared) {
                is PreparedRequestResult.Ready -> {
                    preparedRequest = prepared.request
                    preparedCitations = prepared.citations
                }
                is PreparedRequestResult.Failed -> {
                    return failPreparation(slot, mapContextError(prepared.error))
                }
            }

            if (slot.cancelled.get()) {
                releaseSlotIfMatches(slot.requestId)
                _generationState.value = GenerationState.Idle
                return SendMessageOutcome.Rejected(
                    ConversationError(
                        category = ConversationErrorCategory.RUNTIME_FAILURE,
                        code = "CANCELLED_BEFORE_START",
                        message = "Message was cancelled before generation started."
                    )
                )
            }

            val pair = createTurnPairUseCase(
                conversationId = conversationId,
                userContent = trimmedPrompt,
                modelId = slot.modelId,
                modelDisplayName = slot.modelDisplayName,
                nowMillis = startedAt
            )
            slot.userMessageId = pair.userMessage.id
            slot.assistantMessageId = pair.assistantMessage.id
            turnPairIds = pair.userMessage.id to pair.assistantMessage.id
            if (preparedCitations.isNotEmpty()) {
                recordCitations(pair.assistantMessage.id, preparedCitations)
            }
        } catch (ce: CancellationException) {
            withContext(NonCancellable) {
                releaseSlotIfMatches(slot.requestId)
                if ((_generationState.value as? GenerationState.Preparing)?.requestId == slot.requestId) {
                    _generationState.value = GenerationState.Idle
                }
            }
            throw ce
        } catch (_: Throwable) {
            return failPreparation(
                slot,
                ConversationError(
                    category = ConversationErrorCategory.PERSISTENCE_FAILURE,
                    code = "TURN_CREATION_FAILED",
                    message = "Could not save your message. Please try again."
                )
            )
        }

        // Step 3: Launch streaming collection on application-scoped IO dispatcher.
        val streamingJob = coordinatorScope.launch {
            runStreamingLoop(
                slot = slot,
                userMessageId = turnPairIds.first,
                assistantMessageId = turnPairIds.second,
                request = preparedRequest
            )
        }
        stateMutex.withLock {
            if (activeSlot?.requestId == slot.requestId) {
                activeSlot?.job = streamingJob
            }
        }

        return SendMessageOutcome.Accepted(
            requestId = requestId,
            conversationId = conversationId,
            userMessageId = turnPairIds.first,
            assistantMessageId = turnPairIds.second
        )
    }

    /**
     * Requests cancellation of the active generation, if any. Safe to call repeatedly or while idle.
     */
    override suspend fun cancelActiveGeneration() {
        val slotToCancel: ActiveGenerationSlot = stateMutex.withLock {
            val current = activeSlot ?: return
            current.cancelled.set(true)
            val userId = current.userMessageId
            val assistantId = current.assistantMessageId
            if (userId != null && assistantId != null && !current.finalized.get()) {
                _generationState.value = GenerationState.Cancelling(
                    requestId = current.requestId,
                    conversationId = current.conversationId,
                    userMessageId = userId,
                    assistantMessageId = assistantId,
                    partialContent = synchronized(current.buffer) { current.buffer.toString() },
                    modelId = current.modelId,
                    modelDisplayName = current.modelDisplayName,
                    startedAtMillis = current.startedAtMillis
                )
            }
            current
        }

        runCatching { localModelRuntime.cancel() }
        slotToCancel.job?.cancel()
    }

    /**
     * Marks stale persisted `STREAMING` messages as `INTERRUPTED`.
     * Refuses to run while an active generation holds the coordinator slot.
     */
    override suspend fun recoverInterruptedMessages(): Int = stateMutex.withLock {
        if (activeSlot != null) return 0
        recoverInterruptedMessagesUseCase()
    }

    private suspend fun runStreamingLoop(
        slot: ActiveGenerationSlot,
        userMessageId: Long,
        assistantMessageId: Long,
        request: GenerationRequest
    ) {
        var emittedChunks = 0
        var chunksSinceFlush = 0
        var lastFlushMillis = clockMillis()
        var stopFlushing = false
        var terminalReceived = false

        _generationState.value = GenerationState.Generating(
            requestId = slot.requestId,
            conversationId = slot.conversationId,
            userMessageId = userMessageId,
            assistantMessageId = assistantMessageId,
            content = "",
            modelId = slot.modelId,
            modelDisplayName = slot.modelDisplayName,
            startedAtMillis = slot.startedAtMillis,
            emittedChunkCount = 0
        )

        try {
            localModelRuntime.generate(request).collect { token ->
                if (slot.cancelled.get()) {
                    throw CancellationException("Generation cancelled by user.")
                }

                if (token.isFinal) {
                    terminalReceived = true
                    val fullText = synchronized(slot.buffer) { slot.buffer.toString() }
                    when (token.finishReason) {
                        FinishReason.EOS,
                        FinishReason.MAX_TOKENS -> finalizeCompleted(
                            slot = slot,
                            userMessageId = userMessageId,
                            assistantMessageId = assistantMessageId,
                            content = fullText
                        )
                        FinishReason.CANCELLED -> finalizeCancelled(
                            slot = slot,
                            userMessageId = userMessageId,
                            assistantMessageId = assistantMessageId,
                            partialContent = fullText
                        )
                        FinishReason.CONTEXT_LIMIT -> finalizeFailed(
                            slot = slot,
                            userMessageId = userMessageId,
                            assistantMessageId = assistantMessageId,
                            partialContent = fullText,
                            error = ConversationError(
                                category = ConversationErrorCategory.CONTEXT_TOO_LARGE,
                                code = "CONTEXT_LIMIT",
                                message = "The conversation reached the model's context limit."
                            )
                        )
                        FinishReason.ERROR,
                        null -> finalizeFailed(
                            slot = slot,
                            userMessageId = userMessageId,
                            assistantMessageId = assistantMessageId,
                            partialContent = fullText,
                            error = ConversationError(
                                category = ConversationErrorCategory.RUNTIME_FAILURE,
                                code = "NATIVE_INFERENCE_FAILED",
                                message = "The local model stopped due to an inference error."
                            )
                        )
                    }
                    return@collect
                }

                if (token.text.isNotEmpty()) {
                    val snapshotText = synchronized(slot.buffer) {
                        slot.buffer.append(token.text)
                        slot.buffer.toString()
                    }
                    emittedChunks++
                    chunksSinceFlush++

                    val loopResult = repetitionLoopDetector.check(snapshotText)
                    if (loopResult is RepetitionLoopDetector.Result.Detected) {
                        runCatching { localModelRuntime.cancel() }
                        finalizeRepetitionLoop(
                            slot = slot,
                            userMessageId = userMessageId,
                            assistantMessageId = assistantMessageId,
                            trimmedContent = loopResult.trimmedContent
                        )
                        throw CancellationException("Generation stopped due to repetition loop.")
                    }

                    if (!slot.cancelled.get() && !slot.finalized.get()) {
                        _generationState.value = GenerationState.Generating(
                            requestId = slot.requestId,
                            conversationId = slot.conversationId,
                            userMessageId = userMessageId,
                            assistantMessageId = assistantMessageId,
                            content = snapshotText,
                            modelId = slot.modelId,
                            modelDisplayName = slot.modelDisplayName,
                            startedAtMillis = slot.startedAtMillis,
                            emittedChunkCount = emittedChunks
                        )
                    }

                    val now = clockMillis()
                    val reachedTokenThreshold = chunksSinceFlush >= persistencePolicy.flushTokenThreshold
                    val reachedTimeThreshold = now - lastFlushMillis >= persistencePolicy.flushIntervalMillis
                    if (!stopFlushing && (reachedTokenThreshold || reachedTimeThreshold)) {
                        val updatedRows = runCatching {
                            conversationRepository.updateStreamingContent(assistantMessageId, snapshotText)
                        }.getOrElse {
                            // Keep streaming in memory; final persistence will surface errors if DB stays down.
                            1
                        }
                        if (updatedRows == 0) {
                            stopFlushing = true
                        }
                        chunksSinceFlush = 0
                        lastFlushMillis = now
                    }
                }
            }

            // Stream ended without an explicit terminal Token(isFinal = true).
            if (!terminalReceived && !slot.finalized.get()) {
                val partialText = synchronized(slot.buffer) { slot.buffer.toString() }
                if (slot.cancelled.get()) {
                    finalizeCancelled(slot, userMessageId, assistantMessageId, partialText)
                } else {
                    finalizeFailed(
                        slot = slot,
                        userMessageId = userMessageId,
                        assistantMessageId = assistantMessageId,
                        partialContent = partialText,
                        error = ConversationError(
                            category = ConversationErrorCategory.UNEXPECTED_STREAM_END,
                            code = "UNEXPECTED_STREAM_END",
                            message = "Response ended unexpectedly before completion."
                        )
                    )
                }
            }
        } catch (ce: CancellationException) {
            withContext(NonCancellable) {
                val partialText = synchronized(slot.buffer) { slot.buffer.toString() }
                finalizeCancelled(slot, userMessageId, assistantMessageId, partialText)
            }
            throw ce
        } catch (ae: AiRuntimeException) {
            withContext(NonCancellable) {
                val partialText = synchronized(slot.buffer) { slot.buffer.toString() }
                if (slot.cancelled.get() || ae.error.code == RuntimeErrorCode.CANCELLED) {
                    finalizeCancelled(slot, userMessageId, assistantMessageId, partialText)
                } else {
                    finalizeFailed(
                        slot = slot,
                        userMessageId = userMessageId,
                        assistantMessageId = assistantMessageId,
                        partialContent = partialText,
                        error = mapRuntimeError(ae.error.code)
                    )
                }
            }
        } catch (_: Throwable) {
            withContext(NonCancellable) {
                val partialText = synchronized(slot.buffer) { slot.buffer.toString() }
                if (slot.cancelled.get()) {
                    finalizeCancelled(slot, userMessageId, assistantMessageId, partialText)
                } else {
                    finalizeFailed(
                        slot = slot,
                        userMessageId = userMessageId,
                        assistantMessageId = assistantMessageId,
                        partialContent = partialText,
                        error = ConversationError(
                            category = ConversationErrorCategory.RUNTIME_FAILURE,
                            code = "UNEXPECTED_FAILURE",
                            message = "Something went wrong while generating the response."
                        )
                    )
                }
            }
        } finally {
            withContext(NonCancellable) {
                releaseSlotIfMatches(slot.requestId)
            }
        }
    }

    private suspend fun finalizeCompleted(
        slot: ActiveGenerationSlot,
        userMessageId: Long,
        assistantMessageId: Long,
        content: String
    ) {
        if (!slot.finalized.compareAndSet(false, true)) return
        val now = clockMillis()
        val durationMs = (now - slot.startedAtMillis).coerceAtLeast(0L)
        val metrics = localModelRuntime.getInferenceMetrics()?.takeIf { it.requestId == slot.requestId }
        val promptTokens = metrics?.promptTokenCount?.takeIf { it > 0 }
        val generatedTokens = metrics?.generatedTokenCount?.takeIf { it > 0 }

        try {
            finalizeMessageUseCase(
                messageId = assistantMessageId,
                conversationId = slot.conversationId,
                content = content,
                status = ChatMessageStatus.COMPLETED,
                promptTokens = promptTokens,
                generatedTokens = generatedTokens,
                durationMs = durationMs,
                updatedAtMillis = now
            )
            _generationState.value = GenerationState.Completed(
                requestId = slot.requestId,
                conversationId = slot.conversationId,
                userMessageId = userMessageId,
                assistantMessageId = assistantMessageId,
                content = content,
                modelId = slot.modelId,
                modelDisplayName = slot.modelDisplayName,
                startedAtMillis = slot.startedAtMillis,
                durationMs = durationMs,
                promptTokens = promptTokens,
                generatedTokens = generatedTokens
            )
            // Passive post-stream extraction runs off the streaming path and must never break chat.
            memoryExtractionCoordinator?.let { extractor ->
                coordinatorScope.launch {
                    runCatching {
                        extractor.extractFromCompletedUserMessage(
                            conversationId = slot.conversationId,
                            userMessageId = userMessageId,
                            userMessageText = slot.userText,
                            role = ChatMessageRole.USER
                        )
                    }
                }
            }
        } catch (_: Throwable) {
            // Leave row in STREAMING so startup recovery can mark it INTERRUPTED.
            _generationState.value = GenerationState.Failed(
                requestId = slot.requestId,
                conversationId = slot.conversationId,
                userMessageId = userMessageId,
                assistantMessageId = assistantMessageId,
                partialContent = content,
                modelId = slot.modelId,
                modelDisplayName = slot.modelDisplayName,
                error = ConversationError(
                    category = ConversationErrorCategory.PERSISTENCE_FAILURE,
                    code = "FINAL_PERSISTENCE_FAILED",
                    message = "Response finished, but could not be saved to local storage."
                ),
                startedAtMillis = slot.startedAtMillis,
                durationMs = durationMs
            )
        }
    }

    private suspend fun finalizeCancelled(
        slot: ActiveGenerationSlot,
        userMessageId: Long,
        assistantMessageId: Long,
        partialContent: String
    ) {
        if (!slot.finalized.compareAndSet(false, true)) return
        val now = clockMillis()
        val durationMs = (now - slot.startedAtMillis).coerceAtLeast(0L)
        val metrics = localModelRuntime.getInferenceMetrics()?.takeIf { it.requestId == slot.requestId }

        try {
            finalizeMessageUseCase(
                messageId = assistantMessageId,
                conversationId = slot.conversationId,
                content = partialContent,
                status = ChatMessageStatus.CANCELLED,
                errorCode = "CANCELLED",
                errorMessage = "Generation stopped.",
                promptTokens = metrics?.promptTokenCount?.takeIf { it > 0 },
                generatedTokens = metrics?.generatedTokenCount?.takeIf { it > 0 },
                durationMs = durationMs,
                updatedAtMillis = now
            )
            _generationState.value = GenerationState.Cancelled(
                requestId = slot.requestId,
                conversationId = slot.conversationId,
                userMessageId = userMessageId,
                assistantMessageId = assistantMessageId,
                partialContent = partialContent,
                modelId = slot.modelId,
                modelDisplayName = slot.modelDisplayName,
                startedAtMillis = slot.startedAtMillis,
                durationMs = durationMs
            )
        } catch (_: Throwable) {
            _generationState.value = GenerationState.Failed(
                requestId = slot.requestId,
                conversationId = slot.conversationId,
                userMessageId = userMessageId,
                assistantMessageId = assistantMessageId,
                partialContent = partialContent,
                modelId = slot.modelId,
                modelDisplayName = slot.modelDisplayName,
                error = ConversationError(
                    category = ConversationErrorCategory.PERSISTENCE_FAILURE,
                    code = "CANCEL_PERSISTENCE_FAILED",
                    message = "Generation stopped, but saving the partial message failed."
                ),
                startedAtMillis = slot.startedAtMillis,
                durationMs = durationMs
            )
        }
    }

    private suspend fun finalizeRepetitionLoop(
        slot: ActiveGenerationSlot,
        userMessageId: Long,
        assistantMessageId: Long,
        trimmedContent: String
    ) {
        if (!slot.finalized.compareAndSet(false, true)) return
        val now = clockMillis()
        val durationMs = (now - slot.startedAtMillis).coerceAtLeast(0L)
        val metrics = localModelRuntime.getInferenceMetrics()?.takeIf { it.requestId == slot.requestId }
        val error = ConversationError(
            category = ConversationErrorCategory.REPETITION_LOOP,
            code = "REPETITION_LOOP_DETECTED",
            message = "Stopped because the model started repeating itself.",
            recoverable = true
        )

        try {
            finalizeMessageUseCase(
                messageId = assistantMessageId,
                conversationId = slot.conversationId,
                content = trimmedContent,
                status = ChatMessageStatus.INTERRUPTED,
                errorCode = error.code,
                errorMessage = error.message,
                promptTokens = metrics?.promptTokenCount?.takeIf { it > 0 },
                generatedTokens = metrics?.generatedTokenCount?.takeIf { it > 0 },
                durationMs = durationMs,
                updatedAtMillis = now
            )
            _generationState.value = GenerationState.Failed(
                requestId = slot.requestId,
                conversationId = slot.conversationId,
                userMessageId = userMessageId,
                assistantMessageId = assistantMessageId,
                partialContent = trimmedContent,
                modelId = slot.modelId,
                modelDisplayName = slot.modelDisplayName,
                error = error,
                startedAtMillis = slot.startedAtMillis,
                durationMs = durationMs
            )
        } catch (_: Throwable) {
            _generationState.value = GenerationState.Failed(
                requestId = slot.requestId,
                conversationId = slot.conversationId,
                userMessageId = userMessageId,
                assistantMessageId = assistantMessageId,
                partialContent = trimmedContent,
                modelId = slot.modelId,
                modelDisplayName = slot.modelDisplayName,
                error = ConversationError(
                    category = ConversationErrorCategory.PERSISTENCE_FAILURE,
                    code = "LOOP_PERSISTENCE_FAILED",
                    message = "Generation stopped due to repetition, but saving the partial message failed."
                ),
                startedAtMillis = slot.startedAtMillis,
                durationMs = durationMs
            )
        }
    }

    private suspend fun finalizeFailed(
        slot: ActiveGenerationSlot,
        userMessageId: Long,
        assistantMessageId: Long,
        partialContent: String,
        error: ConversationError
    ) {
        if (!slot.finalized.compareAndSet(false, true)) return
        val now = clockMillis()
        val durationMs = (now - slot.startedAtMillis).coerceAtLeast(0L)
        val metrics = localModelRuntime.getInferenceMetrics()?.takeIf { it.requestId == slot.requestId }

        try {
            finalizeMessageUseCase(
                messageId = assistantMessageId,
                conversationId = slot.conversationId,
                content = partialContent,
                status = ChatMessageStatus.ERROR,
                errorCode = error.code,
                errorMessage = error.message,
                promptTokens = metrics?.promptTokenCount?.takeIf { it > 0 },
                generatedTokens = metrics?.generatedTokenCount?.takeIf { it > 0 },
                durationMs = durationMs,
                updatedAtMillis = now
            )
            _generationState.value = GenerationState.Failed(
                requestId = slot.requestId,
                conversationId = slot.conversationId,
                userMessageId = userMessageId,
                assistantMessageId = assistantMessageId,
                partialContent = partialContent,
                modelId = slot.modelId,
                modelDisplayName = slot.modelDisplayName,
                error = error,
                startedAtMillis = slot.startedAtMillis,
                durationMs = durationMs
            )
        } catch (_: Throwable) {
            _generationState.value = GenerationState.Failed(
                requestId = slot.requestId,
                conversationId = slot.conversationId,
                userMessageId = userMessageId,
                assistantMessageId = assistantMessageId,
                partialContent = partialContent,
                modelId = slot.modelId,
                modelDisplayName = slot.modelDisplayName,
                error = ConversationError(
                    category = ConversationErrorCategory.PERSISTENCE_FAILURE,
                    code = "ERROR_PERSISTENCE_FAILED",
                    message = "Generation failed and the error state could not be saved."
                ),
                startedAtMillis = slot.startedAtMillis,
                durationMs = durationMs
            )
        }
    }

    private suspend fun failPreparation(
        slot: ActiveGenerationSlot,
        error: ConversationError
    ): SendMessageOutcome.Rejected {
        val durationMs = (clockMillis() - slot.startedAtMillis).coerceAtLeast(0L)
        releaseSlotIfMatches(slot.requestId)
        _generationState.value = GenerationState.Failed(
            requestId = slot.requestId,
            conversationId = slot.conversationId,
            userMessageId = slot.userMessageId,
            assistantMessageId = slot.assistantMessageId,
            partialContent = "",
            modelId = slot.modelId,
            modelDisplayName = slot.modelDisplayName,
            error = error,
            startedAtMillis = slot.startedAtMillis,
            durationMs = durationMs
        )
        return SendMessageOutcome.Rejected(error)
    }

    private fun recordCitations(assistantMessageId: Long, citations: List<KnowledgeCitation>) {
        if (assistantMessageId <= 0L || citations.isEmpty()) return
        val updated = LinkedHashMap(_citationsByMessageId.value)
        updated[assistantMessageId] = citations.toList()
        while (updated.size > MAX_CACHED_CITATIONS) {
            val oldestKey = updated.keys.firstOrNull() ?: break
            updated.remove(oldestKey)
        }
        _citationsByMessageId.value = updated
    }

    private suspend fun releaseSlotIfMatches(requestId: String) {
        stateMutex.withLock {
            if (activeSlot?.requestId == requestId) {
                activeSlot = null
            }
        }
    }

    private companion object {
        const val MAX_CACHED_CITATIONS = 200
    }

    private fun mapContextError(error: ContextBuildError): ConversationError = when (error) {
        is ContextBuildError.InvalidContextWindow,
        is ContextBuildError.InvalidOutputReservation,
        is ContextBuildError.InvalidBudgetConfiguration -> ConversationError(
            category = ConversationErrorCategory.CONTEXT_CONFIG_UNAVAILABLE,
            code = "CONTEXT_CONFIG_INVALID",
            message = "Active model context configuration is invalid."
        )
        is ContextBuildError.SystemPromptTooLarge,
        is ContextBuildError.UserPromptTooLarge,
        is ContextBuildError.InsufficientBudgetAfterRequiredContent -> ConversationError(
            category = ConversationErrorCategory.CONTEXT_TOO_LARGE,
            code = "CONTEXT_TOO_LARGE",
            message = "Your message is too long for the active model's context window."
        )
    }

    private fun mapRuntimeError(code: RuntimeErrorCode): ConversationError = when (code) {
        RuntimeErrorCode.RUNTIME_CLOSED -> ConversationError(
            category = ConversationErrorCategory.MODEL_UNLOADED,
            code = code.name,
            message = "The active model was unloaded during generation."
        )
        RuntimeErrorCode.RUNTIME_BUSY -> ConversationError(
            category = ConversationErrorCategory.RUNTIME_BUSY,
            code = code.name,
            message = "The local AI runtime is currently busy."
        )
        RuntimeErrorCode.RUNTIME_NOT_READY -> ConversationError(
            category = ConversationErrorCategory.RUNTIME_NOT_READY,
            code = code.name,
            message = "The local AI runtime is not ready."
        )
        RuntimeErrorCode.CONTEXT_LIMIT_EXCEEDED -> ConversationError(
            category = ConversationErrorCategory.CONTEXT_TOO_LARGE,
            code = code.name,
            message = "The conversation exceeded the active model's context window."
        )
        RuntimeErrorCode.INSUFFICIENT_MEMORY -> ConversationError(
            category = ConversationErrorCategory.RUNTIME_FAILURE,
            code = code.name,
            message = "Not enough free memory is available to complete this response."
        )
        else -> ConversationError(
            category = ConversationErrorCategory.RUNTIME_FAILURE,
            code = code.name,
            message = "The local AI model encountered an error while responding."
        )
    }
}

