package com.prem.tejas.domain.memory

import com.prem.tejas.domain.model.MemoryApprovalStatus
import com.prem.tejas.domain.model.MemoryCategory
import com.prem.tejas.domain.model.ProfileMemoryItem
import com.prem.tejas.domain.validation.ProfileValidator
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Deterministic duplicate and conflict detector operating on active approved memories.
 *
 * - Ignores `REJECTED`, `PENDING_REVIEW`, `superseded`, and expired rows.
 * - Does not claim semantic contradiction detection beyond normalized text matching.
 */
@Singleton
class MemoryDuplicateDetector @Inject constructor() {

    fun check(
        category: MemoryCategory,
        normalizedTitle: String,
        content: String,
        existingMemories: List<ProfileMemoryItem>,
        nowMillis: Long,
        excludeMemoryId: Long? = null
    ): DuplicateCheckResult {
        val normalizedContent = ProfileValidator.normalizeEntryKey(content)
        val activeSameCategory = existingMemories.filter { item ->
            item.id != excludeMemoryId &&
                item.category == category &&
                item.approvalStatus == MemoryApprovalStatus.APPROVED &&
                item.supersededById == null &&
                (item.expiresAtMillis == null || item.expiresAtMillis > nowMillis)
        }

        val sameTitle = activeSameCategory.firstOrNull {
            ProfileValidator.normalizeEntryKey(it.title) == normalizedTitle
        }
        if (sameTitle != null) {
            return if (ProfileValidator.normalizeEntryKey(sameTitle.content) == normalizedContent) {
                DuplicateCheckResult.ExactDuplicate(sameTitle.id)
            } else {
                DuplicateCheckResult.PotentialConflict(
                    existingId = sameTitle.id,
                    reason = "An active memory with the same title already exists with different content."
                )
            }
        }

        val sameContent = activeSameCategory.firstOrNull {
            ProfileValidator.normalizeEntryKey(it.content) == normalizedContent
        }
        if (sameContent != null) {
            return DuplicateCheckResult.ExactDuplicate(sameContent.id)
        }

        return DuplicateCheckResult.None
    }
}

