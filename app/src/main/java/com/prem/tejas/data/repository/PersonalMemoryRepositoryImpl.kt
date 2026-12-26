package com.prem.tejas.data.repository

import com.prem.tejas.core.common.IoDispatcher
import com.prem.tejas.data.local.DatabaseTransactionRunner
import com.prem.tejas.data.local.dao.ProfileDao
import com.prem.tejas.data.local.entity.ProfileMemoryEntity
import com.prem.tejas.data.local.entity.UserProfileEntity
import com.prem.tejas.data.mapper.toDomain
import com.prem.tejas.domain.memory.DuplicateCheckResult
import com.prem.tejas.domain.memory.MemoryCandidate
import com.prem.tejas.domain.memory.MemoryCandidateValidator
import com.prem.tejas.domain.memory.MemoryDuplicateDetector
import com.prem.tejas.domain.memory.MemoryPersistenceResult
import com.prem.tejas.domain.memory.MemoryValidationResult
import com.prem.tejas.domain.model.MemoryApprovalStatus
import com.prem.tejas.domain.model.MemoryCategory
import com.prem.tejas.domain.model.MemorySourceType
import com.prem.tejas.domain.model.ProfileMemoryItem
import com.prem.tejas.domain.model.UserProfile
import com.prem.tejas.domain.repository.PersonalMemoryRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PersonalMemoryRepositoryImpl @Inject constructor(
    private val profileDao: ProfileDao,
    private val transactionRunner: DatabaseTransactionRunner,
    private val validator: MemoryCandidateValidator,
    private val duplicateDetector: MemoryDuplicateDetector,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : PersonalMemoryRepository {

    override fun observeApprovedActiveMemories(nowMillis: Long): Flow<List<ProfileMemoryItem>> =
        profileDao.observeApprovedActiveMemories(nowMillis = nowMillis)
            .map { list -> list.map { it.toDomain() } }

    override suspend fun getApprovedActiveMemories(nowMillis: Long): List<ProfileMemoryItem> =
        withContext(ioDispatcher) {
            val profile = profileDao.getProfile()
            if (profile != null && !profile.memoryEnabled) return@withContext emptyList()
            profileDao.getApprovedActiveMemories(nowMillis = nowMillis).map { it.toDomain() }
        }

    override fun observePendingMemories(nowMillis: Long): Flow<List<ProfileMemoryItem>> =
        profileDao.observePendingMemories(nowMillis = nowMillis)
            .map { list -> list.map { it.toDomain() } }

    override suspend fun getPendingMemories(nowMillis: Long): List<ProfileMemoryItem> =
        withContext(ioDispatcher) {
            val profile = profileDao.getProfile()
            if (profile != null && !profile.memoryEnabled) return@withContext emptyList()
            profileDao.getPendingMemories(nowMillis = nowMillis).map { it.toDomain() }
        }

    override suspend fun saveManualMemory(
        category: MemoryCategory,
        title: String,
        content: String,
        tags: List<String>,
        expiresAtMillis: Long?,
        nowMillis: Long
    ): MemoryPersistenceResult = withContext(ioDispatcher) {
        val parent = ensureProfileRow(nowMillis)
        if (!parent.memoryEnabled) {
            return@withContext MemoryPersistenceResult.Disabled(
                reasonCode = "MEMORY_DISABLED",
                message = "Memory is paused. Enable memory to save new items."
            )
        }
        val candidate = MemoryCandidate(
            profileId = parent.id,
            category = category,
            title = title,
            content = content,
            approvalStatus = MemoryApprovalStatus.APPROVED,
            sourceType = MemorySourceType.MANUAL,
            confidence = 1.0f,
            tags = tags,
            expiresAtMillis = expiresAtMillis,
            createdAtMillis = nowMillis
        )
        persistValidatedCandidate(candidate, nowMillis, requireApprovedUnique = true)
    }

    override suspend fun saveExplicitChatMemory(
        candidate: MemoryCandidate,
        nowMillis: Long
    ): MemoryPersistenceResult = withContext(ioDispatcher) {
        val parent = ensureProfileRow(nowMillis)
        if (!parent.memoryEnabled) {
            return@withContext MemoryPersistenceResult.Disabled(
                reasonCode = "MEMORY_DISABLED",
                message = "Memory is paused. Enable memory to save new items."
            )
        }
        // Allowed even when memoryAutoExtractEnabled == false because the user explicitly requested it.
        val normalizedCandidate = candidate.copy(
            profileId = parent.id,
            sourceType = MemorySourceType.EXPLICIT_CHAT_COMMAND
        )
        persistValidatedCandidate(
            candidate = normalizedCandidate,
            nowMillis = nowMillis,
            requireApprovedUnique = normalizedCandidate.approvalStatus == MemoryApprovalStatus.APPROVED
        )
    }

    override suspend fun savePendingSuggestion(
        candidate: MemoryCandidate,
        nowMillis: Long
    ): MemoryPersistenceResult = withContext(ioDispatcher) {
        val parent = ensureProfileRow(nowMillis)
        if (!parent.memoryEnabled) {
            return@withContext MemoryPersistenceResult.Disabled(
                reasonCode = "MEMORY_DISABLED",
                message = "Memory is paused."
            )
        }
        if (!parent.memoryAutoExtractEnabled) {
            return@withContext MemoryPersistenceResult.Disabled(
                reasonCode = "AUTO_EXTRACT_DISABLED",
                message = "Automatic memory suggestions are disabled."
            )
        }
        // Passive suggestions ALWAYS enter PENDING_REVIEW.
        val pendingCandidate = candidate.copy(
            profileId = parent.id,
            approvalStatus = MemoryApprovalStatus.PENDING_REVIEW,
            sourceType = MemorySourceType.CONVERSATION_SUGGESTION
        )
        persistValidatedCandidate(
            candidate = pendingCandidate,
            nowMillis = nowMillis,
            requireApprovedUnique = true
        )
    }

    override suspend fun approvePendingMemory(
        memoryId: Long,
        nowMillis: Long,
        allowReplaceOnConflict: Boolean
    ): MemoryPersistenceResult = withContext(ioDispatcher) {
        val parent = ensureProfileRow(nowMillis)
        if (!parent.memoryEnabled) {
            return@withContext MemoryPersistenceResult.Disabled(
                reasonCode = "MEMORY_DISABLED",
                message = "Memory is paused. Enable memory to approve suggestions."
            )
        }
        val existing = profileDao.getMemoryItemById(memoryId)
            ?: return@withContext MemoryPersistenceResult.NotFound(memoryId)

        val candidate = MemoryCandidate(
            profileId = existing.profileId,
            category = existing.category,
            title = existing.title,
            content = existing.content,
            approvalStatus = MemoryApprovalStatus.APPROVED,
            sourceType = MemorySourceType.EXPLICIT_CHAT_COMMAND,
            sourceConversationId = existing.sourceConversationId,
            sourceMessageId = existing.sourceMessageId,
            confidence = existing.confidence,
            tags = existing.tags?.split(",")?.filter { it.isNotBlank() }.orEmpty(),
            expiresAtMillis = existing.expiresAtMillis,
            createdAtMillis = existing.createdAtMillis
        )
        val validation = validator.validate(candidate, nowMillis)
        if (validation !is MemoryValidationResult.Valid) {
            return@withContext validation.toPersistenceFailure()
        }

        val activeList = profileDao.getApprovedActiveMemories(nowMillis).map { it.toDomain() }
        val dup = duplicateDetector.check(
            category = existing.category,
            normalizedTitle = validation.normalizedTitle,
            content = validation.cleanedContent,
            existingMemories = activeList,
            nowMillis = nowMillis,
            excludeMemoryId = memoryId
        )
        when (dup) {
            is DuplicateCheckResult.ExactDuplicate ->
                MemoryPersistenceResult.Duplicate(
                    existingId = dup.existingId,
                    message = "An identical active memory already exists."
                )
            is DuplicateCheckResult.PotentialConflict -> {
                if (!allowReplaceOnConflict) {
                    MemoryPersistenceResult.ReviewRequired(
                        reasonCode = "MEMORY_CONFLICT",
                        message = dup.reason,
                        existingId = dup.existingId
                    )
                } else {
                    transactionRunner.runInTransaction {
                        profileDao.markMemorySuperseded(dup.existingId, memoryId, nowMillis)
                        profileDao.updateMemoryApprovalStatus(
                            memoryId = memoryId,
                            status = MemoryApprovalStatus.APPROVED,
                            updatedAtMillis = nowMillis
                        )
                    }
                    val updated = profileDao.getMemoryItemById(memoryId)!!.toDomain()
                    MemoryPersistenceResult.Replaced(newMemory = updated, supersededId = dup.existingId)
                }
            }
            DuplicateCheckResult.None -> {
                profileDao.updateMemoryApprovalStatus(
                    memoryId = memoryId,
                    status = MemoryApprovalStatus.APPROVED,
                    updatedAtMillis = nowMillis
                )
                MemoryPersistenceResult.Saved(profileDao.getMemoryItemById(memoryId)!!.toDomain())
            }
        }
    }

    override suspend fun rejectPendingMemory(
        memoryId: Long,
        nowMillis: Long
    ): MemoryPersistenceResult = withContext(ioDispatcher) {
        val existing = profileDao.getMemoryItemById(memoryId)
            ?: return@withContext MemoryPersistenceResult.NotFound(memoryId)
        profileDao.updateMemoryApprovalStatus(
            memoryId = existing.id,
            status = MemoryApprovalStatus.REJECTED,
            updatedAtMillis = nowMillis
        )
        MemoryPersistenceResult.Saved(profileDao.getMemoryItemById(memoryId)!!.toDomain())
    }

    override suspend fun updateMemory(
        memoryId: Long,
        category: MemoryCategory,
        title: String,
        content: String,
        tags: List<String>,
        expiresAtMillis: Long?,
        nowMillis: Long
    ): MemoryPersistenceResult = withContext(ioDispatcher) {
        val parent = ensureProfileRow(nowMillis)
        if (!parent.memoryEnabled) {
            return@withContext MemoryPersistenceResult.Disabled(
                reasonCode = "MEMORY_DISABLED",
                message = "Memory is paused. Enable memory to edit items."
            )
        }
        val existing = profileDao.getMemoryItemById(memoryId)
            ?: return@withContext MemoryPersistenceResult.NotFound(memoryId)

        val candidate = MemoryCandidate(
            profileId = existing.profileId,
            category = category,
            title = title,
            content = content,
            approvalStatus = existing.approvalStatus,
            sourceType = existing.sourceType,
            sourceConversationId = existing.sourceConversationId,
            sourceMessageId = existing.sourceMessageId,
            confidence = existing.confidence,
            tags = tags,
            expiresAtMillis = expiresAtMillis,
            createdAtMillis = existing.createdAtMillis
        )
        val validation = validator.validate(candidate, nowMillis)
        if (validation !is MemoryValidationResult.Valid) {
            return@withContext validation.toPersistenceFailure()
        }

        if (existing.approvalStatus == MemoryApprovalStatus.APPROVED) {
            val activeList = profileDao.getApprovedActiveMemories(nowMillis).map { it.toDomain() }
            val dup = duplicateDetector.check(
                category = category,
                normalizedTitle = validation.normalizedTitle,
                content = validation.cleanedContent,
                existingMemories = activeList,
                nowMillis = nowMillis,
                excludeMemoryId = memoryId
            )
            if (dup is DuplicateCheckResult.ExactDuplicate) {
                return@withContext MemoryPersistenceResult.Duplicate(
                    existingId = dup.existingId,
                    message = "An identical active memory already exists."
                )
            }
            if (dup is DuplicateCheckResult.PotentialConflict) {
                return@withContext MemoryPersistenceResult.ReviewRequired(
                    reasonCode = "MEMORY_CONFLICT",
                    message = dup.reason,
                    existingId = dup.existingId
                )
            }
        }

        val updatedEntity = existing.copy(
            category = category,
            title = validation.cleanedTitle,
            normalizedTitle = validation.normalizedTitle,
            content = validation.cleanedContent,
            tags = validation.normalizedTags,
            expiresAtMillis = expiresAtMillis,
            updatedAtMillis = nowMillis
        )
        profileDao.updateMemoryItem(updatedEntity)
        MemoryPersistenceResult.Saved(updatedEntity.toDomain())
    }

    override suspend fun replaceMemory(
        oldMemoryId: Long,
        replacement: MemoryCandidate,
        nowMillis: Long
    ): MemoryPersistenceResult = withContext(ioDispatcher) {
        val parent = ensureProfileRow(nowMillis)
        if (!parent.memoryEnabled) {
            return@withContext MemoryPersistenceResult.Disabled(
                reasonCode = "MEMORY_DISABLED",
                message = "Memory is paused. Enable memory to replace items."
            )
        }
        profileDao.getMemoryItemById(oldMemoryId)
            ?: return@withContext MemoryPersistenceResult.NotFound(oldMemoryId)

        val candidate = replacement.copy(
            profileId = parent.id,
            approvalStatus = MemoryApprovalStatus.APPROVED
        )
        val validation = validator.validate(candidate, nowMillis)
        if (validation !is MemoryValidationResult.Valid) {
            return@withContext validation.toPersistenceFailure()
        }

        val newId = profileDao.replaceAndApproveMemory(
            oldMemoryId = oldMemoryId,
            replacement = ProfileMemoryEntity(
                profileId = parent.id,
                category = candidate.category,
                title = validation.cleanedTitle,
                normalizedTitle = validation.normalizedTitle,
                content = validation.cleanedContent,
                approvalStatus = MemoryApprovalStatus.APPROVED,
                sourceType = candidate.sourceType,
                sourceConversationId = candidate.sourceConversationId,
                sourceMessageId = candidate.sourceMessageId,
                confidence = candidate.confidence,
                tags = validation.normalizedTags,
                expiresAtMillis = candidate.expiresAtMillis,
                supersededById = null,
                createdAtMillis = candidate.createdAtMillis,
                updatedAtMillis = nowMillis
            ),
            updatedAtMillis = nowMillis
        )
        MemoryPersistenceResult.Replaced(
            newMemory = profileDao.getMemoryItemById(newId)!!.toDomain(),
            supersededId = oldMemoryId
        )
    }

    override suspend fun markMemoryUsed(memoryId: Long, usedAtMillis: Long) =
        withContext(ioDispatcher) {
            profileDao.updateMemoryLastUsedAt(memoryId, usedAtMillis)
            Unit
        }

    override suspend fun deleteMemory(memoryId: Long) = withContext(ioDispatcher) {
        profileDao.deleteMemoryItemById(memoryId)
    }

    override suspend fun clearAllMemories() = withContext(ioDispatcher) {
        profileDao.clearAllMemoryItems()
    }

    override suspend fun handleConversationDeleted(conversationId: Long) =
        withContext(ioDispatcher) {
            profileDao.handleConversationDeleted(conversationId)
        }

    private suspend fun persistValidatedCandidate(
        candidate: MemoryCandidate,
        nowMillis: Long,
        requireApprovedUnique: Boolean
    ): MemoryPersistenceResult {
        val validation = validator.validate(candidate, nowMillis)
        if (validation !is MemoryValidationResult.Valid) {
            return validation.toPersistenceFailure()
        }

        if (requireApprovedUnique) {
            val activeList = profileDao.getApprovedActiveMemories(nowMillis).map { it.toDomain() }
            when (
                val dup = duplicateDetector.check(
                    category = candidate.category,
                    normalizedTitle = validation.normalizedTitle,
                    content = validation.cleanedContent,
                    existingMemories = activeList,
                    nowMillis = nowMillis
                )
            ) {
                is DuplicateCheckResult.ExactDuplicate -> {
                    return MemoryPersistenceResult.Duplicate(
                        existingId = dup.existingId,
                        message = "An identical active memory already exists."
                    )
                }
                is DuplicateCheckResult.PotentialConflict -> {
                    return MemoryPersistenceResult.ReviewRequired(
                        reasonCode = "MEMORY_CONFLICT",
                        message = dup.reason,
                        existingId = dup.existingId
                    )
                }
                DuplicateCheckResult.None -> Unit
            }
        }

        val entity = ProfileMemoryEntity(
            profileId = candidate.profileId,
            category = candidate.category,
            title = validation.cleanedTitle,
            normalizedTitle = validation.normalizedTitle,
            content = validation.cleanedContent,
            approvalStatus = candidate.approvalStatus,
            sourceType = candidate.sourceType,
            sourceConversationId = candidate.sourceConversationId,
            sourceMessageId = candidate.sourceMessageId,
            confidence = candidate.confidence,
            tags = validation.normalizedTags,
            expiresAtMillis = candidate.expiresAtMillis,
            supersededById = null,
            createdAtMillis = candidate.createdAtMillis,
            updatedAtMillis = nowMillis
        )
        val id = profileDao.insertMemoryItem(entity)
        return MemoryPersistenceResult.Saved(entity.copy(id = id).toDomain())
    }

    private suspend fun ensureProfileRow(nowMillis: Long): UserProfileEntity {
        val existing = profileDao.getProfile()
        if (existing != null) return existing
        val created = UserProfileEntity(
            id = UserProfile.SINGLE_PROFILE_ID,
            createdAtMillis = nowMillis,
            updatedAtMillis = nowMillis
        )
        profileDao.upsert(created)
        return created
    }

    private fun MemoryValidationResult.toPersistenceFailure(): MemoryPersistenceResult = when (this) {
        is MemoryValidationResult.InvalidInput ->
            MemoryPersistenceResult.Invalid(reasonCode = reasonCode, message = message)
        is MemoryValidationResult.BlockedSensitive ->
            MemoryPersistenceResult.BlockedSensitive(reasonCode = reasonCode, message = message)
        is MemoryValidationResult.ReviewRequired ->
            MemoryPersistenceResult.ReviewRequired(reasonCode = reasonCode, message = message)
        is MemoryValidationResult.Valid ->
            error("Unexpected Valid validation result")
    }
}

