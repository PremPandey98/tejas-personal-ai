package com.prem.tejas.domain.memory

import com.prem.tejas.domain.model.MemoryApprovalStatus
import com.prem.tejas.domain.model.MemoryCategory
import com.prem.tejas.domain.model.MemorySourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryCandidateValidatorTest {

    private val validator = MemoryCandidateValidator()
    private val now = 1_700_000_000_000L

    private fun baseCandidate(
        title: String = "Code Style",
        content: String = "Prefers concise Kotlin examples",
        approvalStatus: MemoryApprovalStatus = MemoryApprovalStatus.APPROVED,
        sourceType: MemorySourceType = MemorySourceType.MANUAL,
        confidence: Float = 1.0f,
        tags: List<String> = listOf("Kotlin", "kotlin", " style "),
        expiresAtMillis: Long? = null,
        createdAtMillis: Long = now - 1000L
    ) = MemoryCandidate(
        category = MemoryCategory.PREFERENCES,
        title = title,
        content = content,
        approvalStatus = approvalStatus,
        sourceType = sourceType,
        confidence = confidence,
        tags = tags,
        expiresAtMillis = expiresAtMillis,
        createdAtMillis = createdAtMillis
    )

    @Test
    fun validCandidate_normalizesTitleAndDeduplicatesTags() {
        val result = validator.validate(baseCandidate(title = "  Code   Style "), now)
        assertTrue(result is MemoryValidationResult.Valid)
        val valid = result as MemoryValidationResult.Valid
        assertEquals("code style", valid.normalizedTitle)
        assertEquals("Code Style", valid.cleanedTitle)
        assertEquals("kotlin,style", valid.normalizedTags)
    }

    @Test
    fun rejectsEmptyAndOversizedFields() {
        assertTrue(validator.validate(baseCandidate(title = "   "), now) is MemoryValidationResult.InvalidInput)
        assertTrue(validator.validate(baseCandidate(content = ""), now) is MemoryValidationResult.InvalidInput)
        assertTrue(
            validator.validate(baseCandidate(content = "a".repeat(501)), now) is MemoryValidationResult.InvalidInput
        )
    }

    @Test
    fun rejectsInvalidConfidenceAndTimestamps() {
        assertTrue(validator.validate(baseCandidate(confidence = 1.5f), now) is MemoryValidationResult.InvalidInput)
        assertTrue(validator.validate(baseCandidate(confidence = Float.NaN), now) is MemoryValidationResult.InvalidInput)
        assertTrue(validator.validate(baseCandidate(createdAtMillis = 0L), now) is MemoryValidationResult.InvalidInput)
        assertTrue(
            validator.validate(baseCandidate(expiresAtMillis = now - 2000L), now) is MemoryValidationResult.InvalidInput
        )
        assertTrue(
            validator.validate(baseCandidate(expiresAtMillis = now - 100L), now) is MemoryValidationResult.InvalidInput
        )
    }

    @Test
    fun rejectsPassiveSuggestionDirectlyMarkedApproved() {
        val result = validator.validate(
            baseCandidate(
                sourceType = MemorySourceType.CONVERSATION_SUGGESTION,
                approvalStatus = MemoryApprovalStatus.APPROVED,
                confidence = 0.99f
            ),
            now
        )
        assertTrue(result is MemoryValidationResult.InvalidInput)
    }

    @Test
    fun blocksSensitiveContentAndFlagsMedicalDisclosureForReview() {
        assertTrue(
            validator.validate(baseCandidate(content = "My password is secretValue99"), now)
                is MemoryValidationResult.BlockedSensitive
        )
        assertTrue(
            validator.validate(baseCandidate(content = "I was diagnosed with migraine"), now)
                is MemoryValidationResult.ReviewRequired
        )
        assertTrue(
            validator.validate(baseCandidate(content = "My UPI PIN 1234"), now)
                is MemoryValidationResult.BlockedSensitive
        )
        assertTrue(
            validator.validate(baseCandidate(content = "IFSC sbin0001234"), now)
                is MemoryValidationResult.BlockedSensitive
        )
    }
}

