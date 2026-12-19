package com.prem.tejas.ai.runtime

/** Terminal reason for a generation stream. */
enum class FinishReason {
    EOS,
    MAX_TOKENS,
    CONTEXT_LIMIT,
    CANCELLED,
    ERROR
}

/**
 * Single streamed emission from [LocalModelRuntime.generate].
 *
 * Intermediate emissions have [isFinal] = `false` and [finishReason] = `null`.
 * A terminal emission carries [isFinal] = `true` and the concluding [finishReason] (possibly with empty [text]).
 */
data class Token(
    val text: String,
    val tokenId: Int,
    val index: Int,
    val isFinal: Boolean,
    val finishReason: FinishReason? = null
)

