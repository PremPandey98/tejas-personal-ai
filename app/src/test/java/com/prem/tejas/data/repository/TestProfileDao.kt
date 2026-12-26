package com.prem.tejas.data.repository

import com.prem.tejas.data.local.dao.ProfileDao
import com.prem.tejas.data.local.entity.ProfileEntryEntity
import com.prem.tejas.data.local.entity.ProfileLearningMethodEntity
import com.prem.tejas.data.local.entity.ProfileMemoryEntity
import com.prem.tejas.data.local.entity.UserProfileEntity
import com.prem.tejas.domain.model.LearningMethod
import com.prem.tejas.domain.model.MemoryApprovalStatus
import com.prem.tejas.domain.model.MemoryCategory
import com.prem.tejas.domain.model.ProfileEntryCategory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

internal class TestProfileDao(
    initialProfile: UserProfileEntity? = UserProfileEntity(id = 1L)
) : ProfileDao {
    var nextMemoryId = 1L
    val profile = MutableStateFlow(initialProfile)
    val memories = MutableStateFlow<List<ProfileMemoryEntity>>(emptyList())
    val entries = MutableStateFlow<List<ProfileEntryEntity>>(emptyList())
    val methods = MutableStateFlow<List<ProfileLearningMethodEntity>>(emptyList())

    override fun observeProfile(id: Long): Flow<UserProfileEntity?> = profile
    override suspend fun getProfile(id: Long): UserProfileEntity? = profile.value
    override suspend fun upsert(entity: UserProfileEntity) {
        profile.value = entity
    }
    override suspend fun deleteProfile(id: Long) {
        profile.value = null
        entries.value = emptyList()
        methods.value = emptyList()
        memories.value = emptyList()
    }

    override fun observeEntries(profileId: Long): Flow<List<ProfileEntryEntity>> = entries
    override suspend fun getEntries(profileId: Long): List<ProfileEntryEntity> = entries.value
    override suspend fun getEntryById(entryId: Long): ProfileEntryEntity? =
        entries.value.firstOrNull { it.id == entryId }
    override suspend fun findEntryByNormalizedValue(
        profileId: Long,
        category: ProfileEntryCategory,
        normalizedValue: String
    ): ProfileEntryEntity? = null
    override suspend fun insertEntry(entry: ProfileEntryEntity): Long = 1L
    override suspend fun updateEntry(entry: ProfileEntryEntity) = Unit
    override suspend fun deleteEntryById(entryId: Long) = Unit

    override fun observeLearningMethods(profileId: Long): Flow<List<ProfileLearningMethodEntity>> = methods
    override suspend fun getLearningMethods(profileId: Long): List<ProfileLearningMethodEntity> = methods.value
    override suspend fun insertLearningMethod(entity: ProfileLearningMethodEntity) = Unit
    override suspend fun deleteLearningMethod(profileId: Long, method: LearningMethod) = Unit

    override fun observeMemoryItems(profileId: Long): Flow<List<ProfileMemoryEntity>> = memories
    override suspend fun getMemoryItems(profileId: Long): List<ProfileMemoryEntity> = memories.value
    override suspend fun getMemoryItemById(memoryId: Long): ProfileMemoryEntity? =
        memories.value.firstOrNull { it.id == memoryId }

    override suspend fun findMemoryByNormalizedTitle(
        profileId: Long,
        category: MemoryCategory,
        normalizedTitle: String
    ): ProfileMemoryEntity? = memories.value.firstOrNull {
        it.profileId == profileId &&
            it.category == category &&
            it.normalizedTitle == normalizedTitle &&
            it.approvalStatus == MemoryApprovalStatus.APPROVED &&
            it.supersededById == null
    }

    override fun observeApprovedActiveMemories(
        nowMillis: Long,
        profileId: Long
    ): Flow<List<ProfileMemoryEntity>> = memories.map { list ->
        list.filter {
            it.profileId == profileId &&
                it.approvalStatus == MemoryApprovalStatus.APPROVED &&
                it.supersededById == null &&
                (it.expiresAtMillis == null || it.expiresAtMillis > nowMillis)
        }
    }

    override suspend fun getApprovedActiveMemories(
        nowMillis: Long,
        profileId: Long
    ): List<ProfileMemoryEntity> = memories.value.filter {
        it.profileId == profileId &&
            it.approvalStatus == MemoryApprovalStatus.APPROVED &&
            it.supersededById == null &&
            (it.expiresAtMillis == null || it.expiresAtMillis > nowMillis)
    }

    override fun observePendingMemories(
        nowMillis: Long,
        profileId: Long
    ): Flow<List<ProfileMemoryEntity>> = memories.map { list ->
        list.filter {
            it.profileId == profileId &&
                it.approvalStatus == MemoryApprovalStatus.PENDING_REVIEW &&
                it.supersededById == null &&
                (it.expiresAtMillis == null || it.expiresAtMillis > nowMillis)
        }
    }

    override suspend fun getPendingMemories(
        nowMillis: Long,
        profileId: Long
    ): List<ProfileMemoryEntity> = memories.value.filter {
        it.profileId == profileId &&
            it.approvalStatus == MemoryApprovalStatus.PENDING_REVIEW &&
            it.supersededById == null &&
            (it.expiresAtMillis == null || it.expiresAtMillis > nowMillis)
    }

    override suspend fun updateMemoryApprovalStatus(
        memoryId: Long,
        status: MemoryApprovalStatus,
        updatedAtMillis: Long
    ): Int {
        var count = 0
        memories.value = memories.value.map {
            if (it.id == memoryId) {
                count++
                it.copy(approvalStatus = status, updatedAtMillis = updatedAtMillis)
            } else it
        }
        return count
    }

    override suspend fun updateMemoryLastUsedAt(memoryId: Long, usedAtMillis: Long): Int {
        var count = 0
        memories.value = memories.value.map {
            if (it.id == memoryId) {
                count++
                it.copy(lastUsedAtMillis = usedAtMillis)
            } else it
        }
        return count
    }

    override suspend fun markMemorySuperseded(
        oldMemoryId: Long,
        replacementId: Long,
        updatedAtMillis: Long
    ): Int {
        var count = 0
        memories.value = memories.value.map {
            if (it.id == oldMemoryId) {
                count++
                it.copy(supersededById = replacementId, updatedAtMillis = updatedAtMillis)
            } else it
        }
        return count
    }

    override suspend fun deletePendingMemoriesForConversation(conversationId: Long): Int {
        val before = memories.value.size
        memories.value = memories.value.filterNot {
            it.sourceConversationId == conversationId &&
                it.approvalStatus == MemoryApprovalStatus.PENDING_REVIEW
        }
        return before - memories.value.size
    }

    override suspend fun clearSourceRefsForConversation(conversationId: Long): Int {
        var count = 0
        memories.value = memories.value.map {
            if (it.sourceConversationId == conversationId &&
                it.approvalStatus != MemoryApprovalStatus.PENDING_REVIEW
            ) {
                count++
                it.copy(sourceConversationId = null, sourceMessageId = null)
            } else it
        }
        return count
    }

    override suspend fun insertMemoryItem(entity: ProfileMemoryEntity): Long {
        val id = nextMemoryId++
        memories.value = listOf(entity.copy(id = id)) + memories.value
        return id
    }

    override suspend fun updateMemoryItem(entity: ProfileMemoryEntity) {
        memories.value = memories.value.map { if (it.id == entity.id) entity else it }
    }

    override suspend fun deleteMemoryItemById(memoryId: Long) {
        memories.value = memories.value.filterNot { it.id == memoryId }
    }

    override suspend fun clearAllMemoryItems(profileId: Long) {
        memories.value = memories.value.filterNot { it.profileId == profileId }
    }
}

