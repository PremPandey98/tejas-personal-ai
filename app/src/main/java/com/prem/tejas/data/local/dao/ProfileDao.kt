package com.prem.tejas.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.prem.tejas.data.local.entity.ProfileEntryEntity
import com.prem.tejas.data.local.entity.ProfileLearningMethodEntity
import com.prem.tejas.data.local.entity.ProfileMemoryEntity
import com.prem.tejas.data.local.entity.UserProfileEntity
import com.prem.tejas.domain.model.LearningMethod
import com.prem.tejas.domain.model.MemoryApprovalStatus
import com.prem.tejas.domain.model.MemoryCategory
import com.prem.tejas.domain.model.ProfileEntryCategory
import com.prem.tejas.domain.model.UserProfile
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {

    @Query("SELECT * FROM user_profile WHERE id = :id LIMIT 1")
    fun observeProfile(id: Long = UserProfile.SINGLE_PROFILE_ID): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profile WHERE id = :id LIMIT 1")
    suspend fun getProfile(id: Long = UserProfile.SINGLE_PROFILE_ID): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: UserProfileEntity)

    @Query("DELETE FROM user_profile WHERE id = :id")
    suspend fun deleteProfile(id: Long = UserProfile.SINGLE_PROFILE_ID)

    @Query("SELECT * FROM profile_entries WHERE profile_id = :profileId ORDER BY created_at_millis ASC, id ASC")
    fun observeEntries(profileId: Long = UserProfile.SINGLE_PROFILE_ID): Flow<List<ProfileEntryEntity>>

    @Query("SELECT * FROM profile_entries WHERE profile_id = :profileId ORDER BY created_at_millis ASC, id ASC")
    suspend fun getEntries(profileId: Long = UserProfile.SINGLE_PROFILE_ID): List<ProfileEntryEntity>

    @Query("SELECT * FROM profile_entries WHERE id = :entryId LIMIT 1")
    suspend fun getEntryById(entryId: Long): ProfileEntryEntity?

    @Query(
        "SELECT * FROM profile_entries WHERE profile_id = :profileId AND category = :category AND normalized_value = :normalizedValue LIMIT 1"
    )
    suspend fun findEntryByNormalizedValue(
        profileId: Long = UserProfile.SINGLE_PROFILE_ID,
        category: ProfileEntryCategory,
        normalizedValue: String
    ): ProfileEntryEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEntry(entry: ProfileEntryEntity): Long

    @Update
    suspend fun updateEntry(entry: ProfileEntryEntity)

    @Query("DELETE FROM profile_entries WHERE id = :entryId")
    suspend fun deleteEntryById(entryId: Long)

    @Query("SELECT * FROM profile_learning_methods WHERE profile_id = :profileId")
    fun observeLearningMethods(
        profileId: Long = UserProfile.SINGLE_PROFILE_ID
    ): Flow<List<ProfileLearningMethodEntity>>

    @Query("SELECT * FROM profile_learning_methods WHERE profile_id = :profileId")
    suspend fun getLearningMethods(
        profileId: Long = UserProfile.SINGLE_PROFILE_ID
    ): List<ProfileLearningMethodEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLearningMethod(entity: ProfileLearningMethodEntity)

    @Query("DELETE FROM profile_learning_methods WHERE profile_id = :profileId AND method = :method")
    suspend fun deleteLearningMethod(
        profileId: Long = UserProfile.SINGLE_PROFILE_ID,
        method: LearningMethod
    )

    @Query("SELECT * FROM profile_memories WHERE profile_id = :profileId ORDER BY updated_at_millis DESC, id DESC")
    fun observeMemoryItems(
        profileId: Long = UserProfile.SINGLE_PROFILE_ID
    ): Flow<List<ProfileMemoryEntity>>

    @Query("SELECT * FROM profile_memories WHERE profile_id = :profileId ORDER BY updated_at_millis DESC, id DESC")
    suspend fun getMemoryItems(
        profileId: Long = UserProfile.SINGLE_PROFILE_ID
    ): List<ProfileMemoryEntity>

    @Query("SELECT * FROM profile_memories WHERE id = :memoryId LIMIT 1")
    suspend fun getMemoryItemById(memoryId: Long): ProfileMemoryEntity?

    @Query(
        """
        SELECT * FROM profile_memories
        WHERE profile_id = :profileId
          AND category = :category
          AND normalized_title = :normalizedTitle
          AND approval_status = 'APPROVED'
          AND superseded_by_id IS NULL
        LIMIT 1
        """
    )
    suspend fun findMemoryByNormalizedTitle(
        profileId: Long = UserProfile.SINGLE_PROFILE_ID,
        category: MemoryCategory,
        normalizedTitle: String
    ): ProfileMemoryEntity?

    @Query(
        """
        SELECT * FROM profile_memories
        WHERE profile_id = :profileId
          AND approval_status = 'APPROVED'
          AND superseded_by_id IS NULL
          AND (expires_at_millis IS NULL OR expires_at_millis > :nowMillis)
        ORDER BY updated_at_millis DESC, id DESC
        """
    )
    fun observeApprovedActiveMemories(
        nowMillis: Long,
        profileId: Long = UserProfile.SINGLE_PROFILE_ID
    ): Flow<List<ProfileMemoryEntity>>

    @Query(
        """
        SELECT * FROM profile_memories
        WHERE profile_id = :profileId
          AND approval_status = 'APPROVED'
          AND superseded_by_id IS NULL
          AND (expires_at_millis IS NULL OR expires_at_millis > :nowMillis)
        ORDER BY updated_at_millis DESC, id DESC
        """
    )
    suspend fun getApprovedActiveMemories(
        nowMillis: Long,
        profileId: Long = UserProfile.SINGLE_PROFILE_ID
    ): List<ProfileMemoryEntity>

    @Query(
        """
        SELECT * FROM profile_memories
        WHERE profile_id = :profileId
          AND approval_status = 'PENDING_REVIEW'
          AND superseded_by_id IS NULL
          AND (expires_at_millis IS NULL OR expires_at_millis > :nowMillis)
        ORDER BY created_at_millis DESC, id DESC
        """
    )
    fun observePendingMemories(
        nowMillis: Long,
        profileId: Long = UserProfile.SINGLE_PROFILE_ID
    ): Flow<List<ProfileMemoryEntity>>

    @Query(
        """
        SELECT * FROM profile_memories
        WHERE profile_id = :profileId
          AND approval_status = 'PENDING_REVIEW'
          AND superseded_by_id IS NULL
          AND (expires_at_millis IS NULL OR expires_at_millis > :nowMillis)
        ORDER BY created_at_millis DESC, id DESC
        """
    )
    suspend fun getPendingMemories(
        nowMillis: Long,
        profileId: Long = UserProfile.SINGLE_PROFILE_ID
    ): List<ProfileMemoryEntity>

    @Query(
        """
        UPDATE profile_memories
        SET approval_status = :status,
            updated_at_millis = :updatedAtMillis
        WHERE id = :memoryId
        """
    )
    suspend fun updateMemoryApprovalStatus(
        memoryId: Long,
        status: MemoryApprovalStatus,
        updatedAtMillis: Long
    ): Int

    @Query(
        """
        UPDATE profile_memories
        SET last_used_at_millis = :usedAtMillis
        WHERE id = :memoryId
        """
    )
    suspend fun updateMemoryLastUsedAt(
        memoryId: Long,
        usedAtMillis: Long
    ): Int

    @Query(
        """
        UPDATE profile_memories
        SET superseded_by_id = :replacementId,
            updated_at_millis = :updatedAtMillis
        WHERE id = :oldMemoryId
        """
    )
    suspend fun markMemorySuperseded(
        oldMemoryId: Long,
        replacementId: Long,
        updatedAtMillis: Long
    ): Int

    @Transaction
    suspend fun replaceAndApproveMemory(
        oldMemoryId: Long,
        replacement: ProfileMemoryEntity,
        updatedAtMillis: Long
    ): Long {
        val newId = insertMemoryItem(
            replacement.copy(
                approvalStatus = MemoryApprovalStatus.APPROVED,
                supersededById = null,
                updatedAtMillis = updatedAtMillis
            )
        )
        markMemorySuperseded(
            oldMemoryId = oldMemoryId,
            replacementId = newId,
            updatedAtMillis = updatedAtMillis
        )
        return newId
    }

    @Query(
        """
        DELETE FROM profile_memories
        WHERE source_conversation_id = :conversationId
          AND approval_status = 'PENDING_REVIEW'
        """
    )
    suspend fun deletePendingMemoriesForConversation(conversationId: Long): Int

    @Query(
        """
        UPDATE profile_memories
        SET source_conversation_id = NULL,
            source_message_id = NULL
        WHERE source_conversation_id = :conversationId
          AND approval_status != 'PENDING_REVIEW'
        """
    )
    suspend fun clearSourceRefsForConversation(conversationId: Long): Int

    /**
     * Approved and rejected memories survive deletion of their source conversation (with source
     * links cleared), while unapproved pending suggestions from that conversation are removed.
     */
    @Transaction
    suspend fun handleConversationDeleted(conversationId: Long) {
        deletePendingMemoriesForConversation(conversationId)
        clearSourceRefsForConversation(conversationId)
    }

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMemoryItem(entity: ProfileMemoryEntity): Long

    @Update
    suspend fun updateMemoryItem(entity: ProfileMemoryEntity)

    @Query("DELETE FROM profile_memories WHERE id = :memoryId")
    suspend fun deleteMemoryItemById(memoryId: Long)

    @Query("DELETE FROM profile_memories WHERE profile_id = :profileId")
    suspend fun clearAllMemoryItems(profileId: Long = UserProfile.SINGLE_PROFILE_ID)
}

