package com.prem.tejas.ai.runtime

import java.util.UUID

/** Role for structured multi-turn conversation messages passed to [LocalModelRuntime.generate]. */
enum class ChatRole(val wireRole: String) {
    SYSTEM("system"),
    USER("user"),
    ASSISTANT("assistant")
}

/** Single conversation turn inside a [GenerationRequest]. */
data class ChatMessage(
    val role: ChatRole,
    val content: String
) {
    init {
        require(content.isNotBlank()) { "ChatMessage content for role=${role.wireRole} must not be blank" }
    }
}

/**
 * Input request for a single offline LLM generation turn.
 *
 * Supports a system prompt, optional multi-turn [conversationHistory], and the active [userPrompt],
 * plus optional per-request [maxOutputTokens] and [sampling] overrides.
 */
data class GenerationRequest(
    val userPrompt: String,
    val systemPrompt: String? = null,
    val conversationHistory: List<ChatMessage> = emptyList(),
    val maxOutputTokens: Int? = null,
    val sampling: SamplingParameters? = null,
    val requestId: String = UUID.randomUUID().toString()
) {
    init {
        validate(maxContextLength = null)
    }

    /**
     * Validates request fields; when [maxContextLength] is provided, ensures [maxOutputTokens]
     * does not exceed the initialized context window.
     */
    fun validate(maxContextLength: Int? = null) {
        require(requestId.isNotBlank()) { "requestId must not be blank" }
        require(userPrompt.isNotBlank()) { "userPrompt must not be blank" }
        if (systemPrompt != null) {
            require(systemPrompt.isNotBlank()) { "systemPrompt must not be blank when provided" }
        }
        if (maxOutputTokens != null) {
            require(maxOutputTokens > 0) {
                "maxOutputTokens must be > 0, got $maxOutputTokens"
            }
            if (maxContextLength != null) {
                require(maxOutputTokens <= maxContextLength) {
                    "maxOutputTokens ($maxOutputTokens) exceeds contextLength ($maxContextLength)"
                }
            }
        }
        sampling?.validate()
    }

    /** Builds ordered [ChatMessage] entries to feed into the native chat template formatter. */
    fun toOrderedMessages(): List<ChatMessage> = buildList {
        if (!systemPrompt.isNullOrBlank()) {
            add(ChatMessage(ChatRole.SYSTEM, systemPrompt))
        }
        addAll(conversationHistory)
        add(ChatMessage(ChatRole.USER, userPrompt))
    }
}

