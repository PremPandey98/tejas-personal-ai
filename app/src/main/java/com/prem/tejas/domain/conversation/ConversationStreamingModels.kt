package com.prem.tejas.domain.conversation

enum class ConversationErrorCategory {
    BLANK_INPUT,
    NO_ACTIVE_MODEL,
    RUNTIME_NOT_READY,
    CONTEXT_CONFIG_UNAVAILABLE,
    CONTEXT_TOO_LARGE,
    MODEL_MISMATCH,
    MODEL_UNLOADED,
    RUNTIME_BUSY,
    REPETITION_LOOP,
    RUNTIME_FAILURE,
    UNEXPECTED_STREAM_END,
    PERSISTENCE_FAILURE
}

data class ConversationError(
    val category: ConversationErrorCategory,
    val code: String,
    val message: String,
    val recoverable: Boolean = true
)

data class StreamingPersistencePolicy(
    val flushIntervalMillis: Long = DEFAULT_FLUSH_INTERVAL_MILLIS,
    val flushTokenThreshold: Int = DEFAULT_FLUSH_TOKEN_THRESHOLD
) {
    init {
        require(flushIntervalMillis >= 0L) { "flushIntervalMillis must be >= 0" }
        require(flushTokenThreshold >= 1) { "flushTokenThreshold must be >= 1" }
    }

    companion object {
        const val DEFAULT_FLUSH_INTERVAL_MILLIS: Long = 250L
        const val DEFAULT_FLUSH_TOKEN_THRESHOLD: Int = 12
    }
}

sealed interface SendMessageOutcome {
    data class Accepted(
        val requestId: String,
        val conversationId: Long,
        val userMessageId: Long,
        val assistantMessageId: Long
    ) : SendMessageOutcome

    data class Rejected(
        val error: ConversationError
    ) : SendMessageOutcome
}

sealed interface GenerationState {
    data object Idle : GenerationState

    data class Preparing(
        val requestId: String,
        val conversationId: Long,
        val modelId: String?,
        val modelDisplayName: String?,
        val startedAtMillis: Long
    ) : GenerationState

    data class Generating(
        val requestId: String,
        val conversationId: Long,
        val userMessageId: Long,
        val assistantMessageId: Long,
        val content: String,
        val modelId: String,
        val modelDisplayName: String,
        val startedAtMillis: Long,
        val emittedChunkCount: Int
    ) : GenerationState

    data class Cancelling(
        val requestId: String,
        val conversationId: Long,
        val userMessageId: Long,
        val assistantMessageId: Long,
        val partialContent: String,
        val modelId: String,
        val modelDisplayName: String,
        val startedAtMillis: Long
    ) : GenerationState

    data class Completed(
        val requestId: String,
        val conversationId: Long,
        val userMessageId: Long,
        val assistantMessageId: Long,
        val content: String,
        val modelId: String,
        val modelDisplayName: String,
        val startedAtMillis: Long,
        val durationMs: Long,
        val promptTokens: Int?,
        val generatedTokens: Int?
    ) : GenerationState

    data class Cancelled(
        val requestId: String,
        val conversationId: Long,
        val userMessageId: Long,
        val assistantMessageId: Long,
        val partialContent: String,
        val modelId: String,
        val modelDisplayName: String,
        val startedAtMillis: Long,
        val durationMs: Long
    ) : GenerationState

    data class Failed(
        val requestId: String,
        val conversationId: Long,
        val userMessageId: Long?,
        val assistantMessageId: Long?,
        val partialContent: String,
        val modelId: String?,
        val modelDisplayName: String?,
        val error: ConversationError,
        val startedAtMillis: Long,
        val durationMs: Long
    ) : GenerationState
}

