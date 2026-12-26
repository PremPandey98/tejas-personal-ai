package com.prem.tejas.domain.conversation

import com.prem.tejas.domain.knowledge.KnowledgeCitation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private val EMPTY_CITATIONS_FLOW: StateFlow<Map<Long, List<KnowledgeCitation>>> =
    MutableStateFlow<Map<Long, List<KnowledgeCitation>>>(emptyMap()).asStateFlow()

/**
 * Domain contract for single-flight streaming generation, implemented by the singleton
 * [ConversationStreamingCoordinator] and injected into Presentation ViewModels via Hilt.
 */
interface ConversationGenerationController {

    val generationState: StateFlow<GenerationState>

    /**
     * In-memory association of retrieved [KnowledgeCitation]s to the exact assistant message ID
     * produced with that context (retained across rotation and conversation switching within the
     * current app process).
     */
    val citationsByMessageId: StateFlow<Map<Long, List<KnowledgeCitation>>>
        get() = EMPTY_CITATIONS_FLOW

    suspend fun sendMessage(
        conversationId: Long,
        userText: String,
        reservedOutputTokens: Int = ContextBudgetConfig.DEFAULT_RESERVED_OUTPUT_TOKENS
    ): SendMessageOutcome

    suspend fun cancelActiveGeneration()

    suspend fun recoverInterruptedMessages(): Int
}

