package com.prem.tejas.domain.conversation

import com.prem.tejas.ai.runtime.GenerationRequest
import com.prem.tejas.ai.runtime.SamplingParameters
import com.prem.tejas.domain.knowledge.KnowledgeCitation
import com.prem.tejas.domain.knowledge.KnowledgeQueryIntentDetector
import com.prem.tejas.domain.knowledge.KnowledgeRetrievalRequest
import com.prem.tejas.domain.knowledge.KnowledgeRetrievalResult
import com.prem.tejas.domain.knowledge.KnowledgeRetrievalService
import com.prem.tejas.domain.memory.MemoryRetrievalResult
import com.prem.tejas.domain.memory.MemoryRetrievalService
import com.prem.tejas.domain.model.ChatMessage
import com.prem.tejas.domain.preferences.AppPreferencesProvider
import kotlinx.coroutines.CancellationException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min

sealed interface PreparedRequestResult {
    data class Ready(
        val request: GenerationRequest,
        val metadata: ContextMetadata,
        val citations: List<KnowledgeCitation> = emptyList()
    ) : PreparedRequestResult

    data class Failed(
        val error: ContextBuildError
    ) : PreparedRequestResult
}

/**
 * Coordinates fresh personalization lookup + token-budgeted context assembly to produce a
 * validated `:ai-runtime` [GenerationRequest].
 *
 * Intentionally does NOT invoke `LocalModelRuntime` or perform streaming.
 */
@Singleton
class GenerationRequestPreparer internal constructor(
    private val preferencesProvider: AppPreferencesProvider,
    private val systemPromptBuilder: SystemPromptBuilder,
    private val memoryRetrievalService: MemoryRetrievalService?,
    private val knowledgeQueryIntentDetector: KnowledgeQueryIntentDetector?,
    private val knowledgeRetrievalService: KnowledgeRetrievalService?,
    @Suppress("UNUSED_PARAMETER") unusedInternalMarker: Unit = Unit
) {
    @Inject
    constructor(
        preferencesProvider: AppPreferencesProvider,
        systemPromptBuilder: SystemPromptBuilder,
        memoryRetrievalService: MemoryRetrievalService,
        knowledgeQueryIntentDetector: KnowledgeQueryIntentDetector,
        knowledgeRetrievalService: KnowledgeRetrievalService
    ) : this(
        preferencesProvider = preferencesProvider,
        systemPromptBuilder = systemPromptBuilder,
        memoryRetrievalService = memoryRetrievalService,
        knowledgeQueryIntentDetector = knowledgeQueryIntentDetector,
        knowledgeRetrievalService = knowledgeRetrievalService,
        unusedInternalMarker = Unit
    )

    constructor(
        preferencesProvider: AppPreferencesProvider,
        systemPromptBuilder: SystemPromptBuilder,
        memoryRetrievalService: MemoryRetrievalService
    ) : this(
        preferencesProvider = preferencesProvider,
        systemPromptBuilder = systemPromptBuilder,
        memoryRetrievalService = memoryRetrievalService,
        knowledgeQueryIntentDetector = null,
        knowledgeRetrievalService = null,
        unusedInternalMarker = Unit
    )

    constructor(
        preferencesProvider: AppPreferencesProvider,
        systemPromptBuilder: SystemPromptBuilder
    ) : this(
        preferencesProvider = preferencesProvider,
        systemPromptBuilder = systemPromptBuilder,
        memoryRetrievalService = null,
        knowledgeQueryIntentDetector = null,
        knowledgeRetrievalService = null,
        unusedInternalMarker = Unit
    )

    private val contextBuilder: ConversationContextBuilder = ConversationContextBuilder()

    suspend fun prepare(
        persistedHistory: List<ChatMessage>,
        latestUserPrompt: String,
        contextWindowTokens: Int,
        reservedOutputTokens: Int = ContextBudgetConfig.DEFAULT_RESERVED_OUTPUT_TOKENS,
        safetyMarginTokens: Int = ContextBudgetConfig.DEFAULT_SAFETY_MARGIN_TOKENS,
        sampling: SamplingParameters? = null,
        requestId: String = UUID.randomUUID().toString(),
        hasPendingMemoryConfirmation: Boolean = false
    ): PreparedRequestResult {
        val budget = ContextBudgetConfig.forContextWindow(
            contextWindowTokens = contextWindowTokens,
            reservedOutputTokens = reservedOutputTokens,
            safetyMarginTokens = safetyMarginTokens
        )

        // Retrieve approved relevant memories ONCE per generation request within a bounded
        // fraction of the available context window so system instructions and history remain safe.
        val availablePromptBudget = (
            budget.contextWindowTokens -
                budget.reservedOutputTokens -
                budget.templateOverheadTokens -
                budget.safetyMarginTokens
            ).coerceAtLeast(0)
        val effectiveMemoryBudget = min(
            MemoryRetrievalService.DEFAULT_MAX_TOKEN_BUDGET,
            availablePromptBudget / 4
        )
        val retrieved: MemoryRetrievalResult = memoryRetrievalService?.retrieveForPrompt(
            query = latestUserPrompt,
            maxTokenBudget = effectiveMemoryBudget
        ) ?: MemoryRetrievalResult.EMPTY

        // Joint budget: knowledge reduces first under tight windows so system prompt,
        // saved memories, user prompt, and history are never starved.
        val remainingAfterMemory = (
            availablePromptBudget - retrieved.totalEstimatedTokens - SYSTEM_PROMPT_RESERVE_TOKENS
            ).coerceAtLeast(0)
        val effectiveKnowledgeBudget = min(
            KnowledgeRetrievalRequest.DEFAULT_MAX_TOKEN_BUDGET,
            remainingAfterMemory / 2
        )

        val shouldRetrieveKnowledge = !hasPendingMemoryConfirmation &&
            knowledgeQueryIntentDetector?.shouldRetrieveKnowledge(
                rawMessage = latestUserPrompt,
                hasPendingMemoryConfirmation = false
            ) == true

        val knowledgeResult: KnowledgeRetrievalResult = if (
            shouldRetrieveKnowledge &&
            knowledgeRetrievalService != null &&
            effectiveKnowledgeBudget >= KnowledgeRetrievalRequest.MIN_ALLOWED_TOKEN_BUDGET
        ) {
            try {
                knowledgeRetrievalService.retrieve(
                    KnowledgeRetrievalRequest(
                        originalQuery = latestUserPrompt,
                        normalizedQuery = latestUserPrompt.trim(),
                        maxChunks = KnowledgeRetrievalRequest.DEFAULT_MAX_CHUNKS,
                        maxTokenBudget = effectiveKnowledgeBudget
                    )
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                KnowledgeRetrievalResult.failed()
            }
        } else {
            KnowledgeRetrievalResult.NOT_APPLICABLE
        }

        // Always fetch the latest resolved preferences — never cache across requests.
        val systemPrompt = systemPromptBuilder.buildCurrent(
            preferencesProvider = preferencesProvider,
            retrievedMemories = retrieved.memories,
            retrievedKnowledge = knowledgeResult.chunks
        )

        // Exclude an immediately preceding false personal-access refusal from generation context
        // ONLY when fresh local knowledge was actually retrieved (persisted history is untouched).
        val refusalFilter = KnowledgeRefusalContextFilter.filterForRetrievedKnowledge(
            persistedHistory = persistedHistory,
            hasRetrievedKnowledge = knowledgeResult.chunks.isNotEmpty()
        )

        return when (
            val result = contextBuilder.build(
                systemPrompt = systemPrompt,
                persistedHistory = refusalFilter.history,
                latestUserPrompt = latestUserPrompt,
                budgetConfig = budget,
                preserveTrailingUnpairedUser = refusalFilter.wasFiltered
            )
        ) {
            is ContextBuildResult.Success -> {
                memoryRetrievalService?.recordUsage(retrieved)
                PreparedRequestResult.Ready(
                    request = result.toGenerationRequest(
                        requestId = requestId,
                        sampling = sampling
                    ),
                    metadata = result.metadata,
                    citations = knowledgeResult.citations
                )
            }
            is ContextBuildResult.Failure -> PreparedRequestResult.Failed(result.error)
        }
    }

    companion object {
        private const val SYSTEM_PROMPT_RESERVE_TOKENS = 180
    }
}

