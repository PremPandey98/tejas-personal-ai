package com.prem.tejas.domain.repository

import com.prem.tejas.domain.model.AiPersonalizationPreferences
import com.prem.tejas.domain.model.LearningMethod
import com.prem.tejas.domain.model.MemoryCategory
import com.prem.tejas.domain.model.ProfileEntryCategory
import com.prem.tejas.domain.model.ProfileField
import com.prem.tejas.domain.model.UserProfile
import com.prem.tejas.domain.model.UserProfileDraft
import kotlinx.coroutines.flow.Flow

interface ProfileRepository {
    fun observeProfile(): Flow<UserProfile?>
    suspend fun getProfile(): UserProfile?
    suspend fun saveProfile(draft: UserProfileDraft): Result<UserProfile>
    suspend fun saveProfilePhoto(sourceUriString: String): Result<UserProfile>
    suspend fun removeProfilePhoto(): Result<UserProfile>
    suspend fun clearField(field: ProfileField): Result<UserProfile>
    suspend fun updateAiPersonalization(preferences: AiPersonalizationPreferences): Result<UserProfile>
    suspend fun clearAiPersonalization(): Result<UserProfile>
    suspend fun addProfileEntry(category: ProfileEntryCategory, value: String): Result<UserProfile>
    suspend fun updateProfileEntry(entryId: Long, newValue: String): Result<UserProfile>
    suspend fun removeProfileEntry(entryId: Long): Result<UserProfile>
    suspend fun updateCareerOverview(currentProfession: String?, careerDirection: String?): Result<UserProfile>
    suspend fun toggleLearningMethod(method: LearningMethod): Result<UserProfile>
    suspend fun setMemoryEnabled(enabled: Boolean): Result<UserProfile>
    suspend fun setMemoryAutoExtractEnabled(enabled: Boolean): Result<UserProfile>
    suspend fun addMemoryItem(category: MemoryCategory, title: String, content: String): Result<UserProfile>
    suspend fun updateMemoryItem(
        memoryId: Long,
        category: MemoryCategory,
        title: String,
        content: String
    ): Result<UserProfile>
    suspend fun deleteMemoryItem(memoryId: Long): Result<UserProfile>
    suspend fun clearAllMemories(): Result<UserProfile>
    suspend fun deleteProfile(): Result<Unit>
}

