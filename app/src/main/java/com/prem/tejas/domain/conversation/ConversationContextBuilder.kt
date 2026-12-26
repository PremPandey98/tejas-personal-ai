package com.prem.tejas.domain.conversation

import com.prem.tejas.ai.runtime.ChatMessage as RuntimeChatMessage
import com.prem.tejas.ai.runtime.ChatRole as RuntimeChatRole
import com.prem.tejas.ai.runtime.GenerationRequest
import com.prem.tejas.ai.runtime.RuntimeConfiguration
import com.prem.tejas.ai.runtime.SamplingParameters
import com.prem.tejas.domain.model.ChatMessage
import com.prem.tejas.domain.model.ChatMessageRole
import com.prem.tejas.domain.model.ChatMessageStatus
import java.util.UUID

/**
 * Budget parameters used to assemble a bounded prompt for the active local model.
 *
 * `availablePromptBudget = contextWindowTokens - reservedOutputTokens - templateOverheadTokens - safetyMarginTokens`
 */
data class ContextBudgetConfig(
    val contextWindowTokens: Int,
    val reservedOutputTokens: Int = DEFAULT_RESERVED_OUTPUT_TOKENS,
    val templateOverheadTokens: Int = DEFAULT_TEMPLATE_OVERHEAD_TOKENS,
    val safetyMarginTokens: Int = DEFAULT_SAFETY_MARGIN_TOKENS
) {
    companion object {
        const val DEFAULT_RESERVED_OUTPUT_TOKENS: Int = RuntimeConfiguration.DEFAULT_MAX_OUTPUT_TOKENS
        const val DEFAULT_TEMPLATE_OVERHEAD_TOKENS: Int = 48
        const val DEFAULT_SAFETY_MARGIN_TOKENS: Int = 64

        fun forContextWindow(
            contextWindowTokens: Int,
            reservedOutputTokens: Int = DEFAULT_RESERVED_OUTPUT_TOKENS,
            safetyMarginTokens: Int = DEFAULT_SAFETY_MARGIN_TOKENS
        ): ContextBudgetConfig = ContextBudgetConfig(
            contextWindowTokens = contextWindowTokens,
            reservedOutputTokens = reservedOutputTokens,
            templateOverheadTokens = DEFAULT_TEMPLATE_OVERHEAD_TOKENS,
            safetyMarginTokens = safetyMarginTokens
        )
    }
}

/**
 * Lightweight telemetry returned with a prepared context.
 * All token counts are approximate estimates unless a native tokenizer is introduced.
 */
data class ContextMetadata(
    val estimatedPromptTokens: Int,
    val estimatedSystemPromptTokens: Int,
    val estimatedUserPromptTokens: Int,
    val estimatedHistoryTokens: Int,
    val contextWindowTokens: Int,
    val reservedOutputTokens: Int,
    val templateOverheadTokens: Int,
    val safetyMarginTokens: Int,
    val retainedHistoryCount: Int,
    val excludedHistoryCount: Int,
    val wasTrimmed: Boolean,
    val isTokenCountApproximate: Boolean = true
)

sealed interface ContextBuildError {
    data class InvalidContextWindow(
        val contextWindowTokens: Int,
        val reason: String
    ) : ContextBuildError

    data class InvalidOutputReservation(
        val reservedOutputTokens: Int,
        val contextWindowTokens: Int,
        val reason: String
    ) : ContextBuildError

    data class InvalidBudgetConfiguration(
        val reason: String
    ) : ContextBuildError

    data class SystemPromptTooLarge(
        val estimatedTokens: Int,
        val availableBudget: Int
    ) : ContextBuildError

    data class UserPromptTooLarge(
        val estimatedTokens: Int,
        val availableBudget: Int
    ) : ContextBuildError

    data class InsufficientBudgetAfterRequiredContent(
        val requiredTokens: Int,
        val availableBudget: Int
    ) : ContextBuildError
}

sealed interface ContextBuildResult {
    data class Success(
        val systemPrompt: String?,
        val history: List<RuntimeChatMessage>,
        val userPrompt: String,
        val maxOutputTokens: Int,
        val metadata: ContextMetadata
    ) : ContextBuildResult {

        /**
         * Converts this bounded context into `:ai-runtime`'s [GenerationRequest] without invoking
         * the runtime. Does NOT apply a chat template because the native llama.cpp engine already
         * applies the GGUF chat template.
         */
        fun toGenerationRequest(
            requestId: String = UUID.randomUUID().toString(),
            sampling: SamplingParameters? = null
        ): GenerationRequest = GenerationRequest(
            userPrompt = userPrompt,
            systemPrompt = systemPrompt,
            conversationHistory = history,
            maxOutputTokens = maxOutputTokens,
            sampling = sampling,
            requestId = requestId
        )
    }

    data class Failure(
        val error: ContextBuildError
    ) : ContextBuildResult
}

/**
 * Selects the newest valid completed turns that fit inside the active model's token budget while
 * preserving the system prompt and latest user request intact.
 *
 * Defensive rules:
 * - Only `COMPLETED` messages with role `USER` or `ASSISTANT` and non-blank content are eligible.
 * - `STREAMING`, `INTERRUPTED`, `CANCELLED`, `ERROR`, and `SYSTEM` history rows are excluded.
 * - A trailing `USER` history entry matching [latestUserPrompt] (after trimming) is deduplicated so
 *   the latest request appears exactly once.
 * - Prefers complete `(USER, ASSISTANT)` turn pairs walking newest → oldest; orphan unmatched
 *   messages are skipped rather than fabricated.
 */
class ConversationContextBuilder(
    private val tokenEstimator: TokenEstimator = ConservativeTokenEstimator()
) {

    fun build(
        systemPrompt: String?,
        persistedHistory: List<ChatMessage>,
        latestUserPrompt: String,
        budgetConfig: ContextBudgetConfig,
        preserveTrailingUnpairedUser: Boolean = false
    ): ContextBuildResult {
        val window = budgetConfig.contextWindowTokens
        if (window < RuntimeConfiguration.MIN_CONTEXT_LENGTH ||
            window > RuntimeConfiguration.MAX_CONTEXT_LENGTH
        ) {
            return ContextBuildResult.Failure(
                ContextBuildError.InvalidContextWindow(
                    contextWindowTokens = window,
                    reason = "Context window ($window) must be in " +
                        "[${RuntimeConfiguration.MIN_CONTEXT_LENGTH}, ${RuntimeConfiguration.MAX_CONTEXT_LENGTH}]."
                )
            )
        }

        val reservedOutput = budgetConfig.reservedOutputTokens
        if (reservedOutput <= 0 || reservedOutput >= window) {
            return ContextBuildResult.Failure(
                ContextBuildError.InvalidOutputReservation(
                    reservedOutputTokens = reservedOutput,
                    contextWindowTokens = window,
                    reason = "Reserved output tokens ($reservedOutput) must be in [1, ${window - 1}]."
                )
            )
        }

        if (budgetConfig.templateOverheadTokens < 0 || budgetConfig.safetyMarginTokens < 0) {
            return ContextBuildResult.Failure(
                ContextBuildError.InvalidBudgetConfiguration(
                    reason = "Template overhead and safety margin must be non-negative."
                )
            )
        }

        val availablePromptBudget =
            window - reservedOutput - budgetConfig.templateOverheadTokens - budgetConfig.safetyMarginTokens
        if (availablePromptBudget <= 0) {
            return ContextBuildResult.Failure(
                ContextBuildError.InvalidBudgetConfiguration(
                    reason = "Available prompt budget ($availablePromptBudget) is non-positive " +
                        "after output reservation ($reservedOutput), template overhead " +
                        "(${budgetConfig.templateOverheadTokens}), and safety margin " +
                        "(${budgetConfig.safetyMarginTokens})."
                )
            )
        }

        val normalizedUserPrompt = latestUserPrompt.trim()
        if (normalizedUserPrompt.isEmpty()) {
            return ContextBuildResult.Failure(
                ContextBuildError.InvalidBudgetConfiguration(
                    reason = "Latest user prompt must not be blank."
                )
            )
        }

        val normalizedSystemPrompt = systemPrompt?.trim()?.takeIf { it.isNotEmpty() }
        val systemTokens = normalizedSystemPrompt?.let(tokenEstimator::estimateMessageTokens) ?: 0
        if (systemTokens > availablePromptBudget) {
            return ContextBuildResult.Failure(
                ContextBuildError.SystemPromptTooLarge(
                    estimatedTokens = systemTokens,
                    availableBudget = availablePromptBudget
                )
            )
        }

        val userTokens = tokenEstimator.estimateMessageTokens(normalizedUserPrompt)
        if (userTokens > availablePromptBudget) {
            return ContextBuildResult.Failure(
                ContextBuildError.UserPromptTooLarge(
                    estimatedTokens = userTokens,
                    availableBudget = availablePromptBudget
                )
            )
        }

        val requiredTokens = systemTokens + userTokens
        if (requiredTokens > availablePromptBudget) {
            return ContextBuildResult.Failure(
                ContextBuildError.InsufficientBudgetAfterRequiredContent(
                    requiredTokens = requiredTokens,
                    availableBudget = availablePromptBudget
                )
            )
        }

        val remainingForHistory = availablePromptBudget - requiredTokens

        // Filter eligible completed user/assistant turns in chronological order.
        val eligible = persistedHistory
            .filter { msg ->
                msg.status == ChatMessageStatus.COMPLETED &&
                    (msg.role == ChatMessageRole.USER || msg.role == ChatMessageRole.ASSISTANT) &&
                    msg.content.isNotBlank()
            }
            .toMutableList()

        // Avoid duplicating the latest user message if the caller already persisted it.
        if (eligible.isNotEmpty() &&
            eligible.last().role == ChatMessageRole.USER &&
            eligible.last().content.trim() == normalizedUserPrompt
        ) {
            eligible.removeAt(eligible.lastIndex)
        }

        val candidatePairs = extractCompleteTurnPairs(eligible)
        val retainedReversed = ArrayList<RuntimeChatMessage>(candidatePairs.size * 2 + 1)
        var usedHistoryTokens = 0
        var retainedCount = 0

        // When an immediately preceding access-refusal assistant reply was filtered out for
        // generation context, preserve its preceding USER message so user intent stays visible.
        if (preserveTrailingUnpairedUser && eligible.isNotEmpty() && eligible.last().role == ChatMessageRole.USER) {
            val trailingUser = eligible.last()
            val trailingUserTokens = tokenEstimator.estimateMessageTokens(trailingUser.content.trim())
            if (trailingUserTokens <= remainingForHistory) {
                retainedReversed.add(
                    RuntimeChatMessage(
                        role = RuntimeChatRole.USER,
                        content = trailingUser.content.trim()
                    )
                )
                usedHistoryTokens += trailingUserTokens
                retainedCount += 1
            }
        }

        for (pair in candidatePairs.asReversed()) {
            val pairTokens = pair.estimatedTokens
            if (usedHistoryTokens + pairTokens <= remainingForHistory) {
                // Append in reverse order (assistant then user) so reversing restores chronology.
                retainedReversed.add(
                    RuntimeChatMessage(
                        role = RuntimeChatRole.ASSISTANT,
                        content = pair.assistant.content.trim()
                    )
                )
                retainedReversed.add(
                    RuntimeChatMessage(
                        role = RuntimeChatRole.USER,
                        content = pair.user.content.trim()
                    )
                )
                usedHistoryTokens += pairTokens
                retainedCount += 2
            } else {
                // Stop at the first older pair that doesn't fit to preserve contiguous recency.
                break
            }
        }

        val retainedHistory = retainedReversed.asReversed()
        val excludedCount = (persistedHistory.size - retainedCount).coerceAtLeast(0)
        val totalEstimatedPrompt =
            budgetConfig.templateOverheadTokens + systemTokens + usedHistoryTokens + userTokens

        return ContextBuildResult.Success(
            systemPrompt = normalizedSystemPrompt,
            history = retainedHistory,
            userPrompt = normalizedUserPrompt,
            maxOutputTokens = reservedOutput,
            metadata = ContextMetadata(
                estimatedPromptTokens = totalEstimatedPrompt,
                estimatedSystemPromptTokens = systemTokens,
                estimatedUserPromptTokens = userTokens,
                estimatedHistoryTokens = usedHistoryTokens,
                contextWindowTokens = window,
                reservedOutputTokens = reservedOutput,
                templateOverheadTokens = budgetConfig.templateOverheadTokens,
                safetyMarginTokens = budgetConfig.safetyMarginTokens,
                retainedHistoryCount = retainedCount,
                excludedHistoryCount = excludedCount,
                wasTrimmed = excludedCount > 0,
                isTokenCountApproximate = tokenEstimator.isApproximate
            )
        )
    }

    private data class TurnPair(
        val user: ChatMessage,
        val assistant: ChatMessage,
        val estimatedTokens: Int
    )

    private fun extractCompleteTurnPairs(chronological: List<ChatMessage>): List<TurnPair> {
        val pairs = ArrayList<TurnPair>(chronological.size / 2)
        var pendingUser: ChatMessage? = null
        for (msg in chronological) {
            when (msg.role) {
                ChatMessageRole.USER -> {
                    // Replace any unmatched prior USER message rather than fabricating a reply.
                    pendingUser = msg
                }
                ChatMessageRole.ASSISTANT -> {
                    val user = pendingUser
                    if (user != null) {
                        val tokens = tokenEstimator.estimateMessageTokens(user.content.trim()) +
                            tokenEstimator.estimateMessageTokens(msg.content.trim())
                        pairs.add(TurnPair(user = user, assistant = msg, estimatedTokens = tokens))
                        pendingUser = null
                    }
                    // Orphan ASSISTANT messages without a preceding USER message are skipped.
                }
                ChatMessageRole.SYSTEM -> Unit
            }
        }
        return pairs
    }
}

