package com.prem.tejas.domain.memory

import com.prem.tejas.core.common.IoDispatcher
import com.prem.tejas.domain.model.MemoryApprovalStatus
import com.prem.tejas.domain.model.MemorySourceType
import com.prem.tejas.domain.repository.PersonalMemoryRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates the mandatory confirmation workflow for explicit "remember this" requests
 * across both TEXT and VOICE interaction modes.
 *
 * Guarantees:
 * - Detecting a remember command NEVER saves immediately.
 * - Confirmation is scoped to a single active `confirmationId` + `conversationId`.
 * - Enforces a configurable timeout (default 30 seconds) using an injectable clock.
 * - Rejects confirmation from assistant messages, mismatched sessions, or replayed IDs.
 * - Re-validates via [MemoryCandidateValidator] and [SensitiveDataGuard] before saving.
 * - Never echoes or logs matched secret values.
 */
@Singleton
class MemoryConfirmationCoordinator internal constructor(
    private val personalMemoryRepository: PersonalMemoryRepository,
    private val classifier: MemoryCandidateClassifier = MemoryCandidateClassifier(),
    private val validator: MemoryCandidateValidator = MemoryCandidateValidator(),
    private val sensitiveDataGuard: SensitiveDataGuard = SensitiveDataGuard(),
    private val timeoutMillis: Long = DEFAULT_TIMEOUT_MS,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
    private val timeoutScope: CoroutineScope = CoroutineScope(SupervisorJob())
) {
    @Inject
    constructor(
        personalMemoryRepository: PersonalMemoryRepository,
        classifier: MemoryCandidateClassifier,
        validator: MemoryCandidateValidator,
        sensitiveDataGuard: SensitiveDataGuard,
        @IoDispatcher ioDispatcher: CoroutineDispatcher
    ) : this(
        personalMemoryRepository = personalMemoryRepository,
        classifier = classifier,
        validator = validator,
        sensitiveDataGuard = sensitiveDataGuard,
        timeoutMillis = DEFAULT_TIMEOUT_MS,
        clockMillis = { System.currentTimeMillis() },
        idGenerator = { UUID.randomUUID().toString() },
        timeoutScope = CoroutineScope(SupervisorJob() + ioDispatcher)
    )

    private val mutex = Mutex()
    private var activePending: PendingMemoryConfirmation? = null
    private var timeoutJob: Job? = null
    private var timeoutJobConfirmationId: String? = null

    private val _state = MutableStateFlow<MemoryConfirmationState>(MemoryConfirmationState.Idle)
    val state: StateFlow<MemoryConfirmationState> = _state.asStateFlow()

    /**
     * Initiates confirmation for an explicit remember command.
     * Pre-validates against [SensitiveDataGuard] and [MemoryCandidateValidator] so blocked
     * secrets are rejected immediately and never enter the confirmation queue.
     */
    suspend fun requestConfirmation(
        conversationId: Long,
        sourceMessageId: Long?,
        mode: MemoryConfirmationMode,
        statement: String
    ): MemoryConfirmationResult = mutex.withLock {
        val cleaned = statement.trim()
        if (cleaned.isEmpty()) {
            return MemoryConfirmationResult.InvalidConfirmation
        }

        val now = clockMillis()

        // Never silently overwrite an active, unexpired confirmation request.
        val existing = activePending
        if (existing != null) {
            if (now >= existing.expiresAtMillis) {
                clearActivePendingLocked()
                _state.value = MemoryConfirmationState.TimedOut(existing.confirmationId)
            } else {
                return MemoryConfirmationResult.AlreadyPending(
                    activeConfirmationId = existing.confirmationId,
                    safeMessage = "Please confirm or cancel the current memory request first."
                )
            }
        }

        val classified = classifier.classify(cleaned, explicitRequest = true)

        // Pre-validate before asking the user to confirm.
        val candidate = MemoryCandidate(
            category = classified.category,
            title = classified.title,
            content = classified.content,
            approvalStatus = MemoryApprovalStatus.APPROVED,
            sourceType = MemorySourceType.EXPLICIT_CHAT_COMMAND,
            sourceConversationId = conversationId,
            sourceMessageId = sourceMessageId,
            confidence = classified.confidence,
            tags = classified.tags,
            createdAtMillis = now
        )

        val guard = sensitiveDataGuard.inspect(candidate.title, candidate.content)
        if (guard.verdict == SensitiveDataVerdict.BLOCKED_SENSITIVE) {
            activePending = null
            _state.value = MemoryConfirmationState.BlockedSensitive(
                reasonCode = guard.reasonCode,
                safeMessage = guard.safeMessage
            )
            return MemoryConfirmationResult.BlockedSensitive(
                reasonCode = guard.reasonCode,
                safeMessage = guard.safeMessage
            )
        }
        if (guard.verdict == SensitiveDataVerdict.REVIEW_REQUIRED) {
            activePending = null
            _state.value = MemoryConfirmationState.BlockedSensitive(
                reasonCode = guard.reasonCode,
                safeMessage = guard.safeMessage
            )
            return MemoryConfirmationResult.ReviewRequired(
                reasonCode = guard.reasonCode,
                safeMessage = guard.safeMessage
            )
        }

        val validation = validator.validate(candidate, now)
        if (validation !is MemoryValidationResult.Valid) {
            activePending = null
            return when (validation) {
                is MemoryValidationResult.BlockedSensitive -> {
                    _state.value = MemoryConfirmationState.BlockedSensitive(
                        reasonCode = validation.reasonCode,
                        safeMessage = validation.message
                    )
                    MemoryConfirmationResult.BlockedSensitive(validation.reasonCode, validation.message)
                }
                is MemoryValidationResult.ReviewRequired -> {
                    _state.value = MemoryConfirmationState.BlockedSensitive(
                        reasonCode = validation.reasonCode,
                        safeMessage = validation.message
                    )
                    MemoryConfirmationResult.ReviewRequired(validation.reasonCode, validation.message)
                }
                is MemoryValidationResult.InvalidInput -> {
                    MemoryConfirmationResult.InvalidConfirmation
                }
                is MemoryValidationResult.Valid -> error("Unreachable")
            }
        }

        val confirmationId = idGenerator()
        val promptText = buildPromptText(mode, validation.cleanedTitle, validation.cleanedContent)
        val pending = PendingMemoryConfirmation(
            confirmationId = confirmationId,
            conversationId = conversationId,
            sourceMessageId = sourceMessageId,
            mode = mode,
            candidate = classified.copy(
                title = validation.cleanedTitle,
                content = validation.cleanedContent
            ),
            promptText = promptText,
            createdAtMillis = now,
            expiresAtMillis = now + timeoutMillis
        )
        activePending = pending
        scheduleTimeoutLocked(confirmationId, timeoutMillis)
        _state.value = MemoryConfirmationState.AwaitingConfirmation(pending)
        MemoryConfirmationResult.Awaiting(pending)
    }

    /**
     * Handles a reply while awaiting explicit confirmation.
     * Enforces session match, optional `confirmationId` match (replay prevention),
     * assistant-message rejection, and timeout expiration.
     */
    suspend fun handleReply(
        conversationId: Long,
        replyText: String,
        isAssistantMessage: Boolean = false,
        confirmationId: String? = null
    ): MemoryConfirmationResult = mutex.withLock {
        if (isAssistantMessage) {
            return MemoryConfirmationResult.InvalidConfirmation
        }

        val pending = activePending ?: return MemoryConfirmationResult.NoPendingConfirmation
        val now = clockMillis()

        // 1. Timeout check
        if (now >= pending.expiresAtMillis) {
            clearActivePendingLocked()
            _state.value = MemoryConfirmationState.TimedOut(pending.confirmationId)
            return MemoryConfirmationResult.TimedOut(pending.confirmationId)
        }

        // 2. Conversation scoping check
        if (pending.conversationId != conversationId) {
            clearActivePendingLocked()
            _state.value = MemoryConfirmationState.Cancelled(
                confirmationId = pending.confirmationId,
                reasonCode = "CONVERSATION_SWITCHED"
            )
            return MemoryConfirmationResult.InvalidSession
        }

        // 3. Replay / confirmationId check
        if (confirmationId != null && confirmationId != pending.confirmationId) {
            return MemoryConfirmationResult.InvalidConfirmation
        }

        val trimmed = replyText.trim()
        if (trimmed.isEmpty()) {
            return MemoryConfirmationResult.Unclear(pending.confirmationId, pending.promptText)
        }

        when (classifyReply(trimmed)) {
            ReplyDecision.AFFIRMATIVE -> {
                // Consume pending and cancel timeout immediately to prevent replay/double-save.
                clearActivePendingLocked()

                val candidate = MemoryCandidate(
                    category = pending.candidate.category,
                    title = pending.candidate.title,
                    content = pending.candidate.content,
                    approvalStatus = MemoryApprovalStatus.APPROVED,
                    sourceType = MemorySourceType.EXPLICIT_CHAT_COMMAND,
                    sourceConversationId = pending.conversationId,
                    sourceMessageId = pending.sourceMessageId,
                    confidence = pending.candidate.confidence,
                    tags = pending.candidate.tags,
                    createdAtMillis = now
                )

                // Re-check SensitiveDataGuard + MemoryCandidateValidator + memory_enabled inside repository.
                val persistenceResult = personalMemoryRepository.saveExplicitChatMemory(
                    candidate = candidate,
                    nowMillis = now
                )
                return when (persistenceResult) {
                    is MemoryPersistenceResult.Saved -> {
                        _state.value = MemoryConfirmationState.Confirmed(
                            confirmationId = pending.confirmationId,
                            memory = persistenceResult.memory
                        )
                        MemoryConfirmationResult.ConfirmedSaved(persistenceResult.memory)
                    }
                    is MemoryPersistenceResult.Replaced -> {
                        _state.value = MemoryConfirmationState.Confirmed(
                            confirmationId = pending.confirmationId,
                            memory = persistenceResult.newMemory
                        )
                        MemoryConfirmationResult.ConfirmedSaved(persistenceResult.newMemory)
                    }
                    is MemoryPersistenceResult.BlockedSensitive -> {
                        _state.value = MemoryConfirmationState.BlockedSensitive(
                            reasonCode = persistenceResult.reasonCode,
                            safeMessage = persistenceResult.message
                        )
                        MemoryConfirmationResult.BlockedSensitive(
                            reasonCode = persistenceResult.reasonCode,
                            safeMessage = persistenceResult.message
                        )
                    }
                    is MemoryPersistenceResult.ReviewRequired -> {
                        _state.value = MemoryConfirmationState.Cancelled(
                            confirmationId = pending.confirmationId,
                            reasonCode = persistenceResult.reasonCode
                        )
                        MemoryConfirmationResult.ReviewRequired(
                            reasonCode = persistenceResult.reasonCode,
                            safeMessage = persistenceResult.message,
                            existingId = persistenceResult.existingId
                        )
                    }
                    is MemoryPersistenceResult.Disabled -> {
                        _state.value = MemoryConfirmationState.Cancelled(
                            confirmationId = pending.confirmationId,
                            reasonCode = persistenceResult.reasonCode
                        )
                        MemoryConfirmationResult.Disabled(
                            reasonCode = persistenceResult.reasonCode,
                            safeMessage = persistenceResult.message
                        )
                    }
                    is MemoryPersistenceResult.Duplicate -> {
                        _state.value = MemoryConfirmationState.Cancelled(
                            confirmationId = pending.confirmationId,
                            reasonCode = "DUPLICATE_MEMORY"
                        )
                        MemoryConfirmationResult.Duplicate(
                            existingId = persistenceResult.existingId,
                            safeMessage = persistenceResult.message
                        )
                    }
                    is MemoryPersistenceResult.Invalid,
                    is MemoryPersistenceResult.NotFound -> {
                        _state.value = MemoryConfirmationState.Cancelled(
                            confirmationId = pending.confirmationId,
                            reasonCode = "INVALID_CANDIDATE"
                        )
                        MemoryConfirmationResult.InvalidConfirmation
                    }
                }
            }
            ReplyDecision.NEGATIVE -> {
                clearActivePendingLocked()
                _state.value = MemoryConfirmationState.Rejected(pending.confirmationId)
                return MemoryConfirmationResult.Rejected(pending.confirmationId)
            }
            ReplyDecision.UNCLEAR -> {
                return MemoryConfirmationResult.Unclear(pending.confirmationId, pending.promptText)
            }
            ReplyDecision.UNRELATED -> {
                clearActivePendingLocked()
                _state.value = MemoryConfirmationState.Cancelled(
                    confirmationId = pending.confirmationId,
                    reasonCode = "UNRELATED_MESSAGE"
                )
                return MemoryConfirmationResult.InvalidSession
            }
        }
    }

    /**
     * Checks whether an active confirmation has timed out and updates state accordingly.
     */
    suspend fun checkTimeout(): MemoryConfirmationState = mutex.withLock {
        val pending = activePending ?: return _state.value
        if (clockMillis() >= pending.expiresAtMillis) {
            clearActivePendingLocked()
            val timedOut = MemoryConfirmationState.TimedOut(pending.confirmationId)
            _state.value = timedOut
            return timedOut
        }
        return _state.value
    }

    suspend fun cancelPending(reasonCode: String = "USER_CANCELLED"): MemoryConfirmationResult =
        mutex.withLock {
            val pending = activePending ?: return MemoryConfirmationResult.NoPendingConfirmation
            clearActivePendingLocked()
            _state.value = MemoryConfirmationState.Cancelled(
                confirmationId = pending.confirmationId,
                reasonCode = reasonCode
            )
            MemoryConfirmationResult.Cancelled(pending.confirmationId, reasonCode)
        }

    suspend fun onConversationSwitched(newConversationId: Long) = mutex.withLock {
        val pending = activePending ?: return
        if (pending.conversationId != newConversationId) {
            clearActivePendingLocked()
            _state.value = MemoryConfirmationState.Cancelled(
                confirmationId = pending.confirmationId,
                reasonCode = "CONVERSATION_SWITCHED"
            )
        }
    }

    private fun scheduleTimeoutLocked(confirmationId: String, delayMs: Long) {
        timeoutJob?.cancel()
        timeoutJobConfirmationId = confirmationId
        timeoutJob = timeoutScope.launch {
            delay(delayMs.coerceAtLeast(0L))
            expireIfMatching(confirmationId)
        }
    }

    private suspend fun expireIfMatching(confirmationId: String) = mutex.withLock {
        val pending = activePending ?: return@withLock
        if (pending.confirmationId != confirmationId) return@withLock
        if (timeoutJobConfirmationId != confirmationId) return@withLock
        activePending = null
        timeoutJob = null
        timeoutJobConfirmationId = null
        _state.value = MemoryConfirmationState.TimedOut(confirmationId)
    }

    private fun clearActivePendingLocked() {
        activePending = null
        timeoutJob?.cancel()
        timeoutJob = null
        timeoutJobConfirmationId = null
    }

    /**
     * Convenience helper driving the voice confirmation contract without bundling STT/TTS logic.
     */
    suspend fun confirmViaVoicePort(
        pending: PendingMemoryConfirmation,
        voicePort: VoiceConfirmationPort
    ): MemoryConfirmationResult {
        val spoken = voicePort.speakPrompt(pending.promptText)
        if (!spoken) {
            return cancelPending(reasonCode = "VOICE_PROMPT_FAILED")
        }
        val remainingMs = (pending.expiresAtMillis - clockMillis()).coerceAtLeast(0L)
        if (remainingMs <= 0L) {
            return when (val timeoutState = checkTimeout()) {
                is MemoryConfirmationState.TimedOut -> MemoryConfirmationResult.TimedOut(timeoutState.confirmationId)
                else -> MemoryConfirmationResult.NoPendingConfirmation
            }
        }
        val reply = voicePort.listenForReply(remainingMs)
            ?: return cancelPending(reasonCode = "VOICE_RECOGNITION_EMPTY")
        return handleReply(
            conversationId = pending.conversationId,
            replyText = reply,
            isAssistantMessage = false,
            confirmationId = pending.confirmationId
        )
    }

    private fun buildPromptText(
        mode: MemoryConfirmationMode,
        title: String,
        content: String
    ): String = when (mode) {
        MemoryConfirmationMode.TEXT ->
            "Should I save this memory?\nTitle: $title\nContent: $content\nReply \"Yes\" to save or \"No\" to cancel."
        MemoryConfirmationMode.VOICE ->
            "I can remember this. Title: $title. Content: $content. Say yes to save it, or no to cancel."
    }

    private fun classifyReply(rawReply: String): ReplyDecision {
        val normalized = rawReply.lowercase()
            .replace(PUNCTUATION_REGEX, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()

        if (normalized in AFFIRMATIVE_EXACT) return ReplyDecision.AFFIRMATIVE
        if (normalized in NEGATIVE_EXACT) return ReplyDecision.NEGATIVE
        if (normalized in UNCLEAR_EXACT) return ReplyDecision.UNCLEAR

        val wordCount = normalized.split(' ').count { it.isNotBlank() }
        if (wordCount <= 2) {
            return ReplyDecision.UNCLEAR
        }
        return ReplyDecision.UNRELATED
    }

    private enum class ReplyDecision {
        AFFIRMATIVE,
        NEGATIVE,
        UNCLEAR,
        UNRELATED
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS = 30_000L
        private val PUNCTUATION_REGEX = Regex("[.,!?;:'\"()]")
        private val WHITESPACE_REGEX = Regex("\\s+")

        private val AFFIRMATIVE_EXACT = setOf(
            "yes", "y", "yeah", "yep", "yup", "sure", "ok", "okay",
            "confirm", "confirmed", "save", "save it", "please save",
            "go ahead", "please do", "do it", "yes please", "yes save it",
            "haan", "ha", "ji", "हाँ", "जी", "si", "sí", "claro"
        )

        private val NEGATIVE_EXACT = setOf(
            "no", "n", "nope", "nah", "cancel", "stop", "reject",
            "dont", "don t", "do not", "dont save", "don t save",
            "do not save", "never mind", "nevermind", "skip", "no thanks",
            "no thank you", "nahi", "nahin", "नहीं"
        )

        private val UNCLEAR_EXACT = setOf(
            "maybe", "perhaps", "hmm", "hm", "uh", "um", "wait",
            "not sure", "i guess", "idk", "later"
        )
    }
}

