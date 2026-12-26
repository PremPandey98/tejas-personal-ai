package com.prem.tejas.domain.memory

import com.prem.tejas.domain.model.MemoryCategory
import com.prem.tejas.domain.model.ProfileMemoryItem

/**
 * Result of running deterministic passive memory extraction on a completed user message.
 * Never carries raw secret values or full user transcripts.
 */
sealed interface MemoryExtractionResult {
    data object NoCandidate : MemoryExtractionResult
    data object SkippedDisabled : MemoryExtractionResult
    data object SkippedAutoExtractDisabled : MemoryExtractionResult
    data object SkippedConversationMissing : MemoryExtractionResult
    data class SkippedDuplicate(val existingId: Long, val isPending: Boolean) : MemoryExtractionResult
    data class BlockedSensitive(val reasonCode: String) : MemoryExtractionResult
    data class ReviewRequired(val reasonCode: String, val existingId: Long? = null) : MemoryExtractionResult
    data class SuggestionCreated(val memory: ProfileMemoryItem) : MemoryExtractionResult
    data class Error(val reasonCode: String) : MemoryExtractionResult
}

/**
 * A classified, pre-persistence memory candidate produced deterministically from user text.
 */
data class ClassifiedMemoryCandidate(
    val category: MemoryCategory,
    val title: String,
    val content: String,
    val confidence: Float,
    val tags: List<String> = emptyList()
)

/**
 * Deterministic classification of user messages that reference memory or "remember".
 */
sealed interface ExplicitMemoryIntent {
    /**
     * Explicit user instruction to save something to memory.
     * [statement] is null when the user referred to context implicitly (e.g. "Remember this").
     */
    data class RememberCommand(val statement: String?) : ExplicitMemoryIntent

    /** Question asking what TEJAS remembers. */
    data object RecallQuestion : ExplicitMemoryIntent

    /** Request to forget or delete a stored memory. */
    data object DeleteMemoryRequest : ExplicitMemoryIntent

    /** Meta-question about how memory works. */
    data object MemoryMetaQuestion : ExplicitMemoryIntent

    /** Not a memory command (includes ordinary uses of the word "remember"). */
    data object None : ExplicitMemoryIntent
}

/**
 * Active interaction mode when confirming an explicit remember request.
 */
enum class MemoryConfirmationMode {
    TEXT,
    VOICE
}

/**
 * Active confirmation request awaiting explicit user approval.
 */
data class PendingMemoryConfirmation(
    val confirmationId: String,
    val conversationId: Long,
    val sourceMessageId: Long?,
    val mode: MemoryConfirmationMode,
    val candidate: ClassifiedMemoryCandidate,
    val promptText: String,
    val createdAtMillis: Long,
    val expiresAtMillis: Long
)

/**
 * Observable lifecycle state for explicit memory confirmation.
 */
sealed interface MemoryConfirmationState {
    data object Idle : MemoryConfirmationState

    data class AwaitingConfirmation(
        val pending: PendingMemoryConfirmation
    ) : MemoryConfirmationState

    data class Confirmed(
        val confirmationId: String,
        val memory: ProfileMemoryItem
    ) : MemoryConfirmationState

    data class Rejected(
        val confirmationId: String
    ) : MemoryConfirmationState

    data class TimedOut(
        val confirmationId: String
    ) : MemoryConfirmationState

    data class Cancelled(
        val confirmationId: String,
        val reasonCode: String
    ) : MemoryConfirmationState

    data class BlockedSensitive(
        val reasonCode: String,
        val safeMessage: String
    ) : MemoryConfirmationState
}

/**
 * Outcome returned synchronously from [MemoryConfirmationCoordinator] operations.
 */
sealed interface MemoryConfirmationResult {
    data class Awaiting(val pending: PendingMemoryConfirmation) : MemoryConfirmationResult
    data class ConfirmedSaved(val memory: ProfileMemoryItem) : MemoryConfirmationResult
    data class Rejected(val confirmationId: String) : MemoryConfirmationResult
    data class TimedOut(val confirmationId: String) : MemoryConfirmationResult
    data class Cancelled(val confirmationId: String, val reasonCode: String) : MemoryConfirmationResult
    data class Unclear(val confirmationId: String, val promptText: String) : MemoryConfirmationResult
    data class BlockedSensitive(val reasonCode: String, val safeMessage: String) : MemoryConfirmationResult
    data class ReviewRequired(val reasonCode: String, val safeMessage: String, val existingId: Long? = null) : MemoryConfirmationResult
    data class Disabled(val reasonCode: String, val safeMessage: String) : MemoryConfirmationResult
    data class Duplicate(val existingId: Long, val safeMessage: String) : MemoryConfirmationResult
    data class AlreadyPending(val activeConfirmationId: String, val safeMessage: String) : MemoryConfirmationResult
    data object NoPendingConfirmation : MemoryConfirmationResult
    data object InvalidConfirmation : MemoryConfirmationResult
    data object InvalidSession : MemoryConfirmationResult
}

/**
 * Clean abstraction for future Phase 6 voice integration (TTS prompt + STT confirmation).
 * Phase 5.5.4 defines this contract without implementing wake-word, STT, or TTS pipelines.
 */
interface VoiceConfirmationPort {
    suspend fun speakPrompt(text: String): Boolean
    suspend fun listenForReply(timeoutMillis: Long): String?
}

