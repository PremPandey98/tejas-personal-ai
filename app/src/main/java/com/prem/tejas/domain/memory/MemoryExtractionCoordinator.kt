package com.prem.tejas.domain.memory

import com.prem.tejas.domain.model.ChatMessageRole
import com.prem.tejas.domain.model.MemoryApprovalStatus
import com.prem.tejas.domain.model.MemorySourceType
import com.prem.tejas.domain.repository.ConversationRepository
import com.prem.tejas.domain.repository.PersonalMemoryRepository
import com.prem.tejas.domain.validation.ProfileValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Orchestrates post-stream deterministic passive memory extraction.
 *
 * Guarantees:
 * - Only processes completed USER-authored messages (never assistant/system text).
 * - Checks conversation existence so deleted conversations never leave orphan suggestions.
 * - Deduplicates against BOTH active APPROVED memories AND existing PENDING_REVIEW suggestions.
 * - Never auto-approves passive candidates.
 * - Deduplicates repeated/concurrent extraction calls for the same `(conversationId, userMessageId)`.
 * - Never throws or breaks chat streaming on unexpected errors.
 * - Never logs raw user message content or secret values.
 */
@Singleton
class MemoryExtractionCoordinator internal constructor(
    private val conversationRepository: ConversationRepository,
    private val personalMemoryRepository: PersonalMemoryRepository,
    private val extractor: MemoryCandidateExtractor = MemoryCandidateExtractor(),
    private val duplicateDetector: MemoryDuplicateDetector = MemoryDuplicateDetector(),
    private val clockMillis: () -> Long = { System.currentTimeMillis() }
) {
    @Inject
    constructor(
        conversationRepository: ConversationRepository,
        personalMemoryRepository: PersonalMemoryRepository,
        extractor: MemoryCandidateExtractor,
        duplicateDetector: MemoryDuplicateDetector
    ) : this(
        conversationRepository = conversationRepository,
        personalMemoryRepository = personalMemoryRepository,
        extractor = extractor,
        duplicateDetector = duplicateDetector,
        clockMillis = { System.currentTimeMillis() }
    )

    private val keyMutex = Mutex()
    private val processedKeys = LinkedHashSet<Pair<Long, Long>>()
    private val inFlightKeys = HashSet<Pair<Long, Long>>()

    suspend fun extractFromCompletedUserMessage(
        conversationId: Long,
        userMessageId: Long,
        userMessageText: String,
        role: ChatMessageRole
    ): MemoryExtractionResult {
        if (role != ChatMessageRole.USER) {
            return MemoryExtractionResult.NoCandidate
        }

        val key = conversationId to userMessageId
        val acquired = keyMutex.withLock {
            if (key in processedKeys || key in inFlightKeys) {
                false
            } else {
                inFlightKeys.add(key)
                true
            }
        }
        if (!acquired) {
            return MemoryExtractionResult.NoCandidate
        }

        var succeeded = false
        return try {
            val result = performExtraction(
                conversationId = conversationId,
                userMessageId = userMessageId,
                userMessageText = userMessageText,
                role = role
            )
            succeeded = true
            result
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            MemoryExtractionResult.Error("EXTRACTION_FAILED")
        } finally {
            withContext(NonCancellable) {
                keyMutex.withLock {
                    inFlightKeys.remove(key)
                    if (succeeded) {
                        if (processedKeys.size >= MAX_PROCESSED_CACHE) {
                            val oldest = processedKeys.iterator()
                            if (oldest.hasNext()) {
                                oldest.next()
                                oldest.remove()
                            }
                        }
                        processedKeys.add(key)
                    }
                }
            }
        }
    }

    private suspend fun performExtraction(
        conversationId: Long,
        userMessageId: Long,
        userMessageText: String,
        role: ChatMessageRole
    ): MemoryExtractionResult {
        // 1. Ensure the source conversation still exists before creating a suggestion.
        if (conversationRepository.getConversation(conversationId) == null) {
            return MemoryExtractionResult.SkippedConversationMissing
        }

        // 2. Deterministic rule-based extraction (never calls LLM or network).
        val classified = extractor.extract(userMessageText, role)
            ?: return MemoryExtractionResult.NoCandidate

        val now = clockMillis()
        val normalizedTitle = ProfileValidator.normalizeEntryKey(classified.title)
        val normalizedContent = ProfileValidator.normalizeEntryKey(classified.content)

        // 3. Deduplicate against existing PENDING_REVIEW suggestions before calling repository.
        val pendingMemories = personalMemoryRepository.getPendingMemories(now)
        val existingPending = pendingMemories.firstOrNull { item ->
            item.category == classified.category &&
                (ProfileValidator.normalizeEntryKey(item.title) == normalizedTitle ||
                    ProfileValidator.normalizeEntryKey(item.content) == normalizedContent)
        }
        if (existingPending != null) {
            return MemoryExtractionResult.SkippedDuplicate(
                existingId = existingPending.id,
                isPending = true
            )
        }

        // 4. Also check active APPROVED memories for exact duplicates or conflicts.
        val activeMemories = personalMemoryRepository.getApprovedActiveMemories(now)
        when (
            val dup = duplicateDetector.check(
                category = classified.category,
                normalizedTitle = normalizedTitle,
                content = classified.content,
                existingMemories = activeMemories,
                nowMillis = now
            )
        ) {
            is DuplicateCheckResult.ExactDuplicate -> {
                return MemoryExtractionResult.SkippedDuplicate(
                    existingId = dup.existingId,
                    isPending = false
                )
            }
            is DuplicateCheckResult.PotentialConflict -> {
                return MemoryExtractionResult.ReviewRequired(
                    reasonCode = "MEMORY_CONFLICT",
                    existingId = dup.existingId
                )
            }
            DuplicateCheckResult.None -> Unit
        }

        // 5. Re-check conversation existence right before write to reduce race window on deletion.
        if (conversationRepository.getConversation(conversationId) == null) {
            return MemoryExtractionResult.SkippedConversationMissing
        }

        // 6. Save as PENDING_REVIEW (repository also enforces memory_enabled & auto_extract flags).
        val candidate = MemoryCandidate(
            category = classified.category,
            title = classified.title,
            content = classified.content,
            approvalStatus = MemoryApprovalStatus.PENDING_REVIEW,
            sourceType = MemorySourceType.CONVERSATION_SUGGESTION,
            sourceConversationId = conversationId,
            sourceMessageId = userMessageId,
            confidence = classified.confidence,
            tags = classified.tags,
            createdAtMillis = now
        )

        return when (val saved = personalMemoryRepository.savePendingSuggestion(candidate, now)) {
            is MemoryPersistenceResult.Saved ->
                MemoryExtractionResult.SuggestionCreated(saved.memory)
            is MemoryPersistenceResult.Replaced ->
                MemoryExtractionResult.SuggestionCreated(saved.newMemory)
            is MemoryPersistenceResult.Disabled -> {
                if (saved.reasonCode == "AUTO_EXTRACT_DISABLED") {
                    MemoryExtractionResult.SkippedAutoExtractDisabled
                } else {
                    MemoryExtractionResult.SkippedDisabled
                }
            }
            is MemoryPersistenceResult.Duplicate ->
                MemoryExtractionResult.SkippedDuplicate(existingId = saved.existingId, isPending = false)
            is MemoryPersistenceResult.BlockedSensitive ->
                MemoryExtractionResult.BlockedSensitive(saved.reasonCode)
            is MemoryPersistenceResult.ReviewRequired ->
                MemoryExtractionResult.ReviewRequired(saved.reasonCode, saved.existingId)
            is MemoryPersistenceResult.Invalid ->
                MemoryExtractionResult.Error(saved.reasonCode)
            is MemoryPersistenceResult.NotFound ->
                MemoryExtractionResult.Error("NOT_FOUND")
        }
    }

    companion object {
        private const val MAX_PROCESSED_CACHE = 256
    }
}

