package com.prem.tejas.domain.memory

import com.prem.tejas.domain.model.MemoryApprovalStatus
import com.prem.tejas.domain.model.MemoryCategory
import com.prem.tejas.domain.model.MemorySourceType
import com.prem.tejas.domain.model.ProfileMemoryItem
import com.prem.tejas.domain.model.UserProfile

data class MemoryCandidate(
    val profileId: Long = UserProfile.SINGLE_PROFILE_ID,
    val category: MemoryCategory,
    val title: String,
    val content: String,
    val approvalStatus: MemoryApprovalStatus,
    val sourceType: MemorySourceType,
    val sourceConversationId: Long? = null,
    val sourceMessageId: Long? = null,
    val confidence: Float = 1.0f,
    val tags: List<String> = emptyList(),
    val expiresAtMillis: Long? = null,
    val createdAtMillis: Long
)

enum class SensitiveDataVerdict {
    SAFE,
    BLOCKED_SENSITIVE,
    REVIEW_REQUIRED,
    INVALID_INPUT
}

/**
 * Structured result from [SensitiveDataGuard].
 * Never includes the raw sensitive text or matched secret value.
 */
data class SensitiveDataCheckResult(
    val verdict: SensitiveDataVerdict,
    val reasonCode: String,
    val safeMessage: String
) {
    val isBlocked: Boolean get() = verdict == SensitiveDataVerdict.BLOCKED_SENSITIVE
    val isSafe: Boolean get() = verdict == SensitiveDataVerdict.SAFE
}

sealed interface MemoryValidationResult {
    data class Valid(
        val normalizedTitle: String,
        val cleanedTitle: String,
        val cleanedContent: String,
        val normalizedTags: String?
    ) : MemoryValidationResult

    data class InvalidInput(
        val reasonCode: String,
        val message: String
    ) : MemoryValidationResult

    data class BlockedSensitive(
        val reasonCode: String,
        val message: String
    ) : MemoryValidationResult

    data class ReviewRequired(
        val reasonCode: String,
        val message: String
    ) : MemoryValidationResult
}

sealed interface DuplicateCheckResult {
    data object None : DuplicateCheckResult

    data class ExactDuplicate(
        val existingId: Long
    ) : DuplicateCheckResult

    data class PotentialConflict(
        val existingId: Long,
        val reason: String
    ) : DuplicateCheckResult
}

sealed interface MemoryPersistenceResult {
    data class Saved(
        val memory: ProfileMemoryItem
    ) : MemoryPersistenceResult

    data class Replaced(
        val newMemory: ProfileMemoryItem,
        val supersededId: Long
    ) : MemoryPersistenceResult

    data class Invalid(
        val reasonCode: String,
        val message: String
    ) : MemoryPersistenceResult

    data class BlockedSensitive(
        val reasonCode: String,
        val message: String
    ) : MemoryPersistenceResult

    data class ReviewRequired(
        val reasonCode: String,
        val message: String,
        val existingId: Long? = null
    ) : MemoryPersistenceResult

    data class Duplicate(
        val existingId: Long,
        val message: String
    ) : MemoryPersistenceResult

    data class Disabled(
        val reasonCode: String,
        val message: String
    ) : MemoryPersistenceResult

    data class NotFound(
        val memoryId: Long
    ) : MemoryPersistenceResult
}

