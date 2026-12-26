package com.prem.tejas.domain.memory

import com.prem.tejas.domain.conversation.ConservativeTokenEstimator
import com.prem.tejas.domain.conversation.TokenEstimator
import com.prem.tejas.domain.model.MemoryApprovalStatus
import com.prem.tejas.domain.model.ProfileMemoryItem
import com.prem.tejas.domain.repository.PersonalMemoryRepository
import com.prem.tejas.domain.validation.ProfileValidator
import kotlinx.coroutines.CancellationException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Retrieves eligible approved personal memories deterministically within strict count and
 * token budgets for system-prompt injection.
 *
 * Guarantees:
 * - Fully offline and deterministic (zero embeddings, zero cloud, zero extra LLM calls).
 * - Enforces ALL eligibility rules defensively (`APPROVED`, non-superseded, non-expired,
 *   non-empty, `SAFE` via [SensitiveDataGuard]).
 * - Respects `memory_enabled = false` (via repository) and still retrieves approved memories
 *   when `memory_auto_extract_enabled = false`.
 * - Enforces strict max count (`5`) and token budget (`<= 160` tokens, or smaller if the
 *   available context budget is tighter).
 * - Propagates [CancellationException] and falls back to [MemoryRetrievalResult.EMPTY] on
 *   ordinary retrieval errors so normal chat never breaks.
 */
@Singleton
class MemoryRetrievalService internal constructor(
    private val personalMemoryRepository: PersonalMemoryRepository,
    private val relevanceScorer: MemoryRelevanceScorer = MemoryRelevanceScorer(),
    private val sensitiveDataGuard: SensitiveDataGuard = SensitiveDataGuard(),
    private val tokenEstimator: TokenEstimator = ConservativeTokenEstimator(),
    private val clockMillis: () -> Long = { System.currentTimeMillis() }
) {
    @Inject
    constructor(
        personalMemoryRepository: PersonalMemoryRepository,
        relevanceScorer: MemoryRelevanceScorer,
        sensitiveDataGuard: SensitiveDataGuard
    ) : this(
        personalMemoryRepository = personalMemoryRepository,
        relevanceScorer = relevanceScorer,
        sensitiveDataGuard = sensitiveDataGuard,
        tokenEstimator = ConservativeTokenEstimator(),
        clockMillis = { System.currentTimeMillis() }
    )

    suspend fun retrieveForPrompt(
        query: String,
        maxMemories: Int = DEFAULT_MAX_MEMORIES,
        maxTokenBudget: Int = DEFAULT_MAX_TOKEN_BUDGET,
        nowMillis: Long = clockMillis()
    ): MemoryRetrievalResult {
        val trimmedQuery = query.trim()
        val effectiveMaxCount = maxMemories.coerceIn(0, DEFAULT_MAX_MEMORIES)
        val effectiveBudget = maxTokenBudget.coerceIn(0, DEFAULT_MAX_TOKEN_BUDGET)
        if (trimmedQuery.isEmpty() || effectiveMaxCount == 0 || effectiveBudget < MIN_SECTION_OVERHEAD_TOKENS) {
            return MemoryRetrievalResult.EMPTY
        }

        val approved = try {
            personalMemoryRepository.getApprovedActiveMemories(nowMillis)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            return MemoryRetrievalResult.EMPTY
        }

        if (approved.isEmpty()) return MemoryRetrievalResult.EMPTY

        val seenKeys = HashSet<String>()
        val scored = approved
            .asSequence()
            .filter { item -> isEligible(item, nowMillis) }
            .filter { item ->
                val dedupeKey = "${item.category.name}|${ProfileValidator.normalizeEntryKey(item.title)}|${ProfileValidator.normalizeEntryKey(item.content)}"
                seenKeys.add(dedupeKey)
            }
            .mapNotNull { item ->
                val s = relevanceScorer.score(trimmedQuery, item, nowMillis)
                if (s >= MemoryRelevanceScorer.MIN_RELEVANCE_SCORE) item to s else null
            }
            .sortedWith(
                compareByDescending<Pair<ProfileMemoryItem, Double>> { it.second }
                    .thenByDescending { it.first.updatedAtMillis }
                    .thenBy { it.first.id }
            )
            .toList()

        if (scored.isEmpty()) return MemoryRetrievalResult.EMPTY

        val selected = ArrayList<RetrievedMemory>(effectiveMaxCount)
        var usedTokens = SECTION_WRAPPER_OVERHEAD_TOKENS

        for ((item, itemScore) in scored) {
            if (selected.size >= effectiveMaxCount) break
            val remainingTokens = effectiveBudget - usedTokens
            if (remainingTokens < MIN_ENTRY_TOKENS) break

            val rawTitle = item.title.trim()
            val rawContent = item.content.trim()
            val safeTitle = SavedMemoryPromptSerializer.sanitize(rawTitle)
            val safeContent = SavedMemoryPromptSerializer.sanitize(rawContent)
            if (safeTitle.isEmpty() || safeContent.isEmpty()) continue

            val formattedFull = SavedMemoryPromptSerializer.formatSanitizedLine(safeTitle, safeContent)
            val fullTokens = tokenEstimator.estimateTextTokens(formattedFull)

            val (finalRawContent, finalTokens) = if (fullTokens <= remainingTokens) {
                rawContent to fullTokens
            } else {
                val truncatedRaw = truncateRawContentToFit(safeTitle, rawContent, remainingTokens)
                    ?: continue
                val formattedTruncated = SavedMemoryPromptSerializer.formatLine(rawTitle, truncatedRaw)
                    ?: continue
                truncatedRaw to tokenEstimator.estimateTextTokens(formattedTruncated)
            }

            selected.add(
                RetrievedMemory(
                    memoryId = item.id,
                    category = item.category,
                    title = rawTitle,
                    content = finalRawContent,
                    score = itemScore,
                    estimatedTokens = finalTokens
                )
            )
            usedTokens += finalTokens
        }

        return if (selected.isEmpty()) {
            MemoryRetrievalResult.EMPTY
        } else {
            MemoryRetrievalResult(
                memories = selected,
                totalEstimatedTokens = usedTokens
            )
        }
    }

    /**
     * Updates `last_used_at_millis` strictly for memories selected into the prompt.
     * Failures never break chat; [CancellationException] always propagates.
     */
    suspend fun recordUsage(
        result: MemoryRetrievalResult,
        usedAtMillis: Long = clockMillis()
    ) {
        if (result.isEmpty) return
        for (memory in result.memories) {
            try {
                personalMemoryRepository.markMemoryUsed(memory.memoryId, usedAtMillis)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Non-fatal: never fail a chat request due to last-used bookkeeping.
            }
        }
    }

    private fun isEligible(item: ProfileMemoryItem, nowMillis: Long): Boolean {
        if (item.approvalStatus != MemoryApprovalStatus.APPROVED) return false
        if (item.supersededById != null) return false
        if (item.expiresAtMillis != null && item.expiresAtMillis <= nowMillis) return false
        if (item.title.isBlank() || item.content.isBlank()) return false
        return sensitiveDataGuard.inspect(item.title, item.content).verdict == SensitiveDataVerdict.SAFE
    }

    private fun truncateRawContentToFit(
        safeTitle: String,
        rawContent: String,
        remainingTokens: Int
    ): String? {
        val words = rawContent.split(WHITESPACE_REGEX).filter { it.isNotBlank() }
        if (words.isEmpty()) return null

        val builder = StringBuilder()
        var best: String? = null
        for (word in words) {
            if (builder.isNotEmpty()) builder.append(' ')
            builder.append(word)
            val candidateRaw = "$builder…"
            val safeCandidate = SavedMemoryPromptSerializer.sanitize(candidateRaw)
            val est = tokenEstimator.estimateTextTokens(
                SavedMemoryPromptSerializer.formatSanitizedLine(safeTitle, safeCandidate)
            )
            if (est <= remainingTokens) {
                best = candidateRaw
            } else {
                break
            }
        }
        return best
    }

    companion object {
        const val DEFAULT_MAX_MEMORIES = 5
        const val DEFAULT_MAX_TOKEN_BUDGET = 160
        const val SECTION_WRAPPER_OVERHEAD_TOKENS = 48
        private const val MIN_SECTION_OVERHEAD_TOKENS = SECTION_WRAPPER_OVERHEAD_TOKENS + 6
        private const val MIN_ENTRY_TOKENS = 6
        private val WHITESPACE_REGEX = Regex("\\s+")
    }
}

