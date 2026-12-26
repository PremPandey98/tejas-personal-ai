package com.prem.tejas.domain.memory

import com.prem.tejas.domain.model.MemoryApprovalStatus
import com.prem.tejas.domain.model.MemorySourceType
import com.prem.tejas.domain.validation.ProfileValidator
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pure Kotlin validator enforcing structural, lifecycle, source-compatibility, and sensitive-data
 * rules before any memory candidate reaches Room persistence.
 */
@Singleton
class MemoryCandidateValidator @Inject constructor(
    private val sensitiveDataGuard: SensitiveDataGuard
) {
    constructor() : this(SensitiveDataGuard())
    fun validate(candidate: MemoryCandidate, nowMillis: Long): MemoryValidationResult {
        val cleanedTitle = ProfileValidator.normalizeEntryValue(candidate.title)
        val cleanedContent = candidate.content.trim()

        if (cleanedTitle.isEmpty()) {
            return MemoryValidationResult.InvalidInput("EMPTY_TITLE", "Memory title cannot be empty.")
        }
        if (cleanedTitle.length > MAX_TITLE_LENGTH) {
            return MemoryValidationResult.InvalidInput(
                "TITLE_TOO_LONG",
                "Memory title must be $MAX_TITLE_LENGTH characters or fewer."
            )
        }
        if (cleanedContent.isEmpty()) {
            return MemoryValidationResult.InvalidInput("EMPTY_CONTENT", "Memory content cannot be empty.")
        }
        if (cleanedContent.length > MAX_CONTENT_LENGTH) {
            return MemoryValidationResult.InvalidInput(
                "CONTENT_TOO_LONG",
                "Memory content must be $MAX_CONTENT_LENGTH characters or fewer."
            )
        }
        if (candidate.confidence.isNaN() || candidate.confidence !in 0.0f..1.0f) {
            return MemoryValidationResult.InvalidInput(
                "INVALID_CONFIDENCE",
                "Confidence must be between 0.0 and 1.0."
            )
        }
        if (candidate.createdAtMillis <= 0L) {
            return MemoryValidationResult.InvalidInput(
                "INVALID_TIMESTAMP",
                "Memory creation timestamp must be positive."
            )
        }
        if (candidate.expiresAtMillis != null && candidate.expiresAtMillis <= candidate.createdAtMillis) {
            return MemoryValidationResult.InvalidInput(
                "INVALID_EXPIRATION",
                "Expiration timestamp must be later than creation time."
            )
        }
        if (candidate.expiresAtMillis != null && candidate.expiresAtMillis <= nowMillis) {
            return MemoryValidationResult.InvalidInput(
                "ALREADY_EXPIRED",
                "Memory expiration time has already passed."
            )
        }

        // Source-type and approval-state compatibility: passive suggestions MUST start PENDING_REVIEW.
        if (candidate.sourceType == MemorySourceType.CONVERSATION_SUGGESTION &&
            candidate.approvalStatus == MemoryApprovalStatus.APPROVED
        ) {
            return MemoryValidationResult.InvalidInput(
                "UNAPPROVED_SUGGESTION_SOURCE",
                "Passive conversation suggestions cannot be created directly as approved."
            )
        }

        val normalizedTags = normalizeTags(candidate.tags)
        if (normalizedTags != null && normalizedTags.length > MAX_TAGS_LENGTH) {
            return MemoryValidationResult.InvalidInput(
                "TAGS_TOO_LONG",
                "Memory tags must be $MAX_TAGS_LENGTH characters or fewer."
            )
        }

        val guardResult = sensitiveDataGuard.inspect(cleanedTitle, cleanedContent)
        when (guardResult.verdict) {
            SensitiveDataVerdict.BLOCKED_SENSITIVE -> {
                return MemoryValidationResult.BlockedSensitive(
                    reasonCode = guardResult.reasonCode,
                    message = guardResult.safeMessage
                )
            }
            SensitiveDataVerdict.REVIEW_REQUIRED -> {
                return MemoryValidationResult.ReviewRequired(
                    reasonCode = guardResult.reasonCode,
                    message = guardResult.safeMessage
                )
            }
            SensitiveDataVerdict.INVALID_INPUT -> {
                return MemoryValidationResult.InvalidInput(
                    reasonCode = guardResult.reasonCode,
                    message = guardResult.safeMessage
                )
            }
            SensitiveDataVerdict.SAFE -> Unit
        }

        val normalizedTitle = ProfileValidator.normalizeEntryKey(cleanedTitle)
        return MemoryValidationResult.Valid(
            normalizedTitle = normalizedTitle,
            cleanedTitle = cleanedTitle,
            cleanedContent = cleanedContent,
            normalizedTags = normalizedTags
        )
    }

    internal fun normalizeTags(rawTags: List<String>): String? {
        val cleaned = rawTags
            .map { ProfileValidator.normalizeEntryKey(it) }
            .filter { it.isNotEmpty() && it.length <= MAX_SINGLE_TAG_LENGTH }
            .distinct()
            .take(MAX_TAG_COUNT)
        return cleaned.takeIf { it.isNotEmpty() }?.joinToString(",")
    }

    companion object {
        const val MAX_TITLE_LENGTH = 80
        const val MAX_CONTENT_LENGTH = 500
        const val MAX_TAG_COUNT = 10
        const val MAX_SINGLE_TAG_LENGTH = 32
        const val MAX_TAGS_LENGTH = 240
    }
}

