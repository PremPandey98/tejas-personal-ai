package com.prem.tejas.data.repository

import com.prem.tejas.core.common.IoDispatcher
import com.prem.tejas.data.local.dao.ProfileDao
import com.prem.tejas.data.local.entity.ProfileEntryEntity
import com.prem.tejas.data.local.entity.ProfileLearningMethodEntity
import com.prem.tejas.data.local.entity.ProfileMemoryEntity
import com.prem.tejas.data.local.entity.UserProfileEntity
import com.prem.tejas.data.mapper.toDomain
import com.prem.tejas.data.profile.ProfilePhotoStorage
import com.prem.tejas.domain.memory.SensitiveDataGuard
import com.prem.tejas.domain.memory.SensitiveDataVerdict
import com.prem.tejas.domain.model.AiPersonalizationPreferences
import com.prem.tejas.domain.model.LearningMethod
import com.prem.tejas.domain.model.MemoryCategory
import com.prem.tejas.domain.model.ProfileEntryCategory
import com.prem.tejas.domain.model.ProfileField
import com.prem.tejas.domain.model.UserProfile
import com.prem.tejas.domain.model.UserProfileDraft
import com.prem.tejas.domain.repository.ProfileRepository
import com.prem.tejas.domain.validation.ProfileValidator
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProfileRepositoryImpl @Inject constructor(
    private val profileDao: ProfileDao,
    private val photoStorage: ProfilePhotoStorage,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val sensitiveDataGuard: SensitiveDataGuard = SensitiveDataGuard()
) : ProfileRepository {

    override fun observeProfile(): Flow<UserProfile?> =
        combine(
            profileDao.observeProfile(),
            profileDao.observeEntries(),
            profileDao.observeLearningMethods(),
            profileDao.observeMemoryItems()
        ) { entity, entries, methods, memories ->
            entity?.let(::sanitizePhotoReference)?.toDomain(entries, methods, memories)
        }.flowOn(ioDispatcher)

    override suspend fun getProfile(): UserProfile? = withContext(ioDispatcher) {
        val entity = profileDao.getProfile()?.let(::sanitizePhotoReference) ?: return@withContext null
        entity.toDomain(
            entries = profileDao.getEntries(),
            learningMethods = profileDao.getLearningMethods(),
            memoryItems = profileDao.getMemoryItems()
        )
    }

    override suspend fun saveProfile(draft: UserProfileDraft): Result<UserProfile> =
        withContext(ioDispatcher) {
            runCatching {
                val validation = ProfileValidator.validate(draft)
                if (!validation.isValid) {
                    val firstError = validation.errors.values.firstOrNull()
                        ?: "Please check your profile inputs."
                    throw IllegalArgumentException(firstError)
                }

                val now = System.currentTimeMillis()
                val existing = profileDao.getProfile()
                val normalized = validation.normalizedDraft
                val existingCreatedAt = existing?.createdAtMillis?.takeIf { it > 0L } ?: now
                val base = existing ?: UserProfileEntity(id = UserProfile.SINGLE_PROFILE_ID)
                val updated = base.copy(
                    id = UserProfile.SINGLE_PROFILE_ID,
                    fullName = normalized.fullName,
                    nickname = normalized.nickname,
                    photoPath = existing?.photoPath?.takeIf { photoStorage.photoExists(it) },
                    dateOfBirth = normalized.dateOfBirth,
                    gender = normalized.gender,
                    location = normalized.location,
                    occupation = normalized.occupation,
                    aboutMe = normalized.aboutMe,
                    email = normalized.email,
                    phoneNumber = normalized.phoneNumber,
                    createdAtMillis = existingCreatedAt,
                    updatedAtMillis = now
                )
                profileDao.upsert(updated)
                loadDomainProfile(updated)
            }
        }

    override suspend fun saveProfilePhoto(sourceUriString: String): Result<UserProfile> =
        withContext(ioDispatcher) {
            var newPhotoPath: String? = null
            runCatching {
                val existing = profileDao.getProfile()
                val oldPhotoPath = existing?.photoPath
                newPhotoPath = photoStorage.importFromUri(sourceUriString)

                val now = System.currentTimeMillis()
                val createdAt = existing?.createdAtMillis?.takeIf { it > 0L } ?: now
                val updated = (existing ?: UserProfileEntity(id = UserProfile.SINGLE_PROFILE_ID)).copy(
                    photoPath = newPhotoPath,
                    createdAtMillis = createdAt,
                    updatedAtMillis = now
                )
                profileDao.upsert(updated)

                if (!oldPhotoPath.isNullOrBlank() && oldPhotoPath != newPhotoPath) {
                    photoStorage.deletePhoto(oldPhotoPath)
                }
                loadDomainProfile(updated)
            }.onFailure {
                newPhotoPath?.let { photoStorage.deletePhoto(it) }
            }
        }

    override suspend fun removeProfilePhoto(): Result<UserProfile> =
        withContext(ioDispatcher) {
            runCatching {
                val existing = profileDao.getProfile()
                    ?: return@runCatching UserProfile()
                val oldPhotoPath = existing.photoPath
                val now = System.currentTimeMillis()
                val updated = existing.copy(
                    photoPath = null,
                    updatedAtMillis = now
                )
                profileDao.upsert(updated)
                photoStorage.deletePhoto(oldPhotoPath)
                loadDomainProfile(updated)
            }
        }

    override suspend fun clearField(field: ProfileField): Result<UserProfile> =
        withContext(ioDispatcher) {
            if (field == ProfileField.PHOTO) {
                return@withContext removeProfilePhoto()
            }
            runCatching {
                val existing = profileDao.getProfile()
                    ?: return@runCatching UserProfile()
                val now = System.currentTimeMillis()
                val updated = when (field) {
                    ProfileField.FULL_NAME -> existing.copy(fullName = null, updatedAtMillis = now)
                    ProfileField.NICKNAME -> existing.copy(nickname = null, updatedAtMillis = now)
                    ProfileField.PHOTO -> existing.copy(photoPath = null, updatedAtMillis = now)
                    ProfileField.DATE_OF_BIRTH -> existing.copy(dateOfBirth = null, updatedAtMillis = now)
                    ProfileField.GENDER -> existing.copy(gender = null, updatedAtMillis = now)
                    ProfileField.LOCATION -> existing.copy(location = null, updatedAtMillis = now)
                    ProfileField.OCCUPATION -> existing.copy(occupation = null, updatedAtMillis = now)
                    ProfileField.ABOUT_ME -> existing.copy(aboutMe = null, updatedAtMillis = now)
                    ProfileField.EMAIL -> existing.copy(email = null, updatedAtMillis = now)
                    ProfileField.PHONE_NUMBER -> existing.copy(phoneNumber = null, updatedAtMillis = now)
                }
                profileDao.upsert(updated)
                loadDomainProfile(updated)
            }
        }

    override suspend fun updateAiPersonalization(
        preferences: AiPersonalizationPreferences
    ): Result<UserProfile> = withContext(ioDispatcher) {
        runCatching {
            val validated = ProfileValidator.validateAiPersonalization(preferences).getOrThrow()
            val now = System.currentTimeMillis()
            val existing = profileDao.getProfile()
            val createdAt = existing?.createdAtMillis?.takeIf { it > 0L } ?: now
            val base = existing ?: UserProfileEntity(id = UserProfile.SINGLE_PROFILE_ID)
            val updated = base.copy(
                id = UserProfile.SINGLE_PROFILE_ID,
                photoPath = existing?.photoPath?.takeIf { photoStorage.photoExists(it) },
                preferredLanguage = validated.preferredLanguageCode,
                communicationStyle = validated.communicationStyle,
                assistantPersonality = validated.personality,
                responseLength = validated.responseLength,
                preferStepByStep = validated.preferStepByStepExplanations,
                technicalKnowledgeLevel = validated.technicalKnowledgeLevel,
                voiceInteractionMode = validated.voiceInteractionMode,
                voiceAutoReadResponses = validated.voiceAutoReadResponses,
                voiceResponsePace = validated.voiceResponsePace,
                proactivityLevel = validated.proactivityLevel,
                createdAtMillis = createdAt,
                updatedAtMillis = now
            )
            profileDao.upsert(updated)
            loadDomainProfile(updated)
        }
    }

    override suspend fun clearAiPersonalization(): Result<UserProfile> =
        withContext(ioDispatcher) {
            runCatching {
                val existing = profileDao.getProfile()
                    ?: return@runCatching UserProfile()
                val now = System.currentTimeMillis()
                val updated = existing.copy(
                    preferredLanguage = null,
                    communicationStyle = null,
                    assistantPersonality = null,
                    responseLength = null,
                    preferStepByStep = null,
                    technicalKnowledgeLevel = null,
                    voiceInteractionMode = null,
                    voiceAutoReadResponses = null,
                    voiceResponsePace = null,
                    proactivityLevel = null,
                    updatedAtMillis = now
                )
                profileDao.upsert(updated)
                loadDomainProfile(updated)
            }
        }

    override suspend fun deleteProfile(): Result<Unit> =
        withContext(ioDispatcher) {
            runCatching {
                val existing = profileDao.getProfile()
                val oldPhotoPath = existing?.photoPath
                profileDao.deleteProfile()
                photoStorage.deletePhoto(oldPhotoPath)
            }
        }

    override suspend fun addProfileEntry(
        category: ProfileEntryCategory,
        value: String
    ): Result<UserProfile> = withContext(ioDispatcher) {
        runCatching {
            val cleaned = ProfileValidator.validateEntryValue(value, category).getOrThrow()
            val normalized = ProfileValidator.normalizeEntryKey(cleaned)
            val duplicate = profileDao.findEntryByNormalizedValue(
                category = category,
                normalizedValue = normalized
            )
            if (duplicate != null) {
                throw IllegalArgumentException("\"$cleaned\" is already in ${category.label}.")
            }

            val now = System.currentTimeMillis()
            val parent = ensureProfileRow(now)
            profileDao.insertEntry(
                ProfileEntryEntity(
                    profileId = parent.id,
                    category = category,
                    value = cleaned,
                    normalizedValue = normalized,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )
            loadDomainProfile(parent)
        }
    }

    override suspend fun updateProfileEntry(
        entryId: Long,
        newValue: String
    ): Result<UserProfile> = withContext(ioDispatcher) {
        runCatching {
            val existingEntry = profileDao.getEntryById(entryId)
                ?: throw IllegalArgumentException("Entry not found.")
            val cleaned = ProfileValidator.validateEntryValue(newValue, existingEntry.category)
                .getOrThrow()
            val normalized = ProfileValidator.normalizeEntryKey(cleaned)
            val duplicate = profileDao.findEntryByNormalizedValue(
                category = existingEntry.category,
                normalizedValue = normalized
            )
            if (duplicate != null && duplicate.id != entryId) {
                throw IllegalArgumentException(
                    "\"$cleaned\" is already in ${existingEntry.category.label}."
                )
            }

            val now = System.currentTimeMillis()
            profileDao.updateEntry(
                existingEntry.copy(
                    value = cleaned,
                    normalizedValue = normalized,
                    updatedAtMillis = now
                )
            )
            val parent = ensureProfileRow(now)
            loadDomainProfile(parent)
        }
    }

    override suspend fun removeProfileEntry(entryId: Long): Result<UserProfile> =
        withContext(ioDispatcher) {
            runCatching {
                profileDao.deleteEntryById(entryId)
                val parent = profileDao.getProfile() ?: return@runCatching UserProfile()
                loadDomainProfile(parent)
            }
        }

    override suspend fun updateCareerOverview(
        currentProfession: String?,
        careerDirection: String?
    ): Result<UserProfile> = withContext(ioDispatcher) {
        runCatching {
            val (profession, direction) = ProfileValidator.validateCareerOverview(
                currentProfession = currentProfession,
                careerDirection = careerDirection
            ).getOrThrow()
            val now = System.currentTimeMillis()
            val existing = profileDao.getProfile()
            val createdAt = existing?.createdAtMillis?.takeIf { it > 0L } ?: now
            val base = existing ?: UserProfileEntity(id = UserProfile.SINGLE_PROFILE_ID)
            val updated = base.copy(
                id = UserProfile.SINGLE_PROFILE_ID,
                photoPath = existing?.photoPath?.takeIf { photoStorage.photoExists(it) },
                occupation = profession,
                careerDirection = direction,
                createdAtMillis = createdAt,
                updatedAtMillis = now
            )
            profileDao.upsert(updated)
            loadDomainProfile(updated)
        }
    }

    override suspend fun toggleLearningMethod(method: LearningMethod): Result<UserProfile> =
        withContext(ioDispatcher) {
            runCatching {
                val now = System.currentTimeMillis()
                val parent = ensureProfileRow(now)
                val currentMethods = profileDao.getLearningMethods()
                val exists = currentMethods.any { it.method == method }
                if (exists) {
                    profileDao.deleteLearningMethod(parent.id, method)
                } else {
                    profileDao.insertLearningMethod(
                        ProfileLearningMethodEntity(
                            profileId = parent.id,
                            method = method
                        )
                    )
                }
                loadDomainProfile(parent)
            }
        }

    override suspend fun setMemoryEnabled(enabled: Boolean): Result<UserProfile> =
        withContext(ioDispatcher) {
            runCatching {
                val now = System.currentTimeMillis()
                val existing = profileDao.getProfile()
                val createdAt = existing?.createdAtMillis?.takeIf { it > 0L } ?: now
                val base = existing ?: UserProfileEntity(id = UserProfile.SINGLE_PROFILE_ID)
                val updated = base.copy(
                    id = UserProfile.SINGLE_PROFILE_ID,
                    photoPath = existing?.photoPath?.takeIf { photoStorage.photoExists(it) },
                    memoryEnabled = enabled,
                    createdAtMillis = createdAt,
                    updatedAtMillis = now
                )
                profileDao.upsert(updated)
                loadDomainProfile(updated)
            }
        }

    override suspend fun setMemoryAutoExtractEnabled(enabled: Boolean): Result<UserProfile> =
        withContext(ioDispatcher) {
            runCatching {
                val now = System.currentTimeMillis()
                val existing = profileDao.getProfile()
                val createdAt = existing?.createdAtMillis?.takeIf { it > 0L } ?: now
                val base = existing ?: UserProfileEntity(id = UserProfile.SINGLE_PROFILE_ID)
                val updated = base.copy(
                    id = UserProfile.SINGLE_PROFILE_ID,
                    photoPath = existing?.photoPath?.takeIf { photoStorage.photoExists(it) },
                    memoryAutoExtractEnabled = enabled,
                    createdAtMillis = createdAt,
                    updatedAtMillis = now
                )
                profileDao.upsert(updated)
                loadDomainProfile(updated)
            }
        }

    override suspend fun addMemoryItem(
        category: MemoryCategory,
        title: String,
        content: String
    ): Result<UserProfile> = withContext(ioDispatcher) {
        runCatching {
            val now = System.currentTimeMillis()
            val parent = ensureProfileRow(now)
            if (!parent.memoryEnabled) {
                throw IllegalStateException("Memory is paused. Enable memory to add items.")
            }
            val (cleanedTitle, cleanedContent) = ProfileValidator.validateMemoryItem(title, content)
                .getOrThrow()
            val guard = sensitiveDataGuard.inspect(cleanedTitle, cleanedContent)
            if (guard.verdict != SensitiveDataVerdict.SAFE) {
                throw IllegalArgumentException(guard.safeMessage)
            }
            val normalizedTitle = ProfileValidator.normalizeEntryKey(cleanedTitle)
            val duplicate = profileDao.findMemoryByNormalizedTitle(
                category = category,
                normalizedTitle = normalizedTitle
            )
            if (duplicate != null) {
                throw IllegalArgumentException("\"$cleanedTitle\" already exists in ${category.label}.")
            }
            profileDao.insertMemoryItem(
                ProfileMemoryEntity(
                    profileId = parent.id,
                    category = category,
                    title = cleanedTitle,
                    normalizedTitle = normalizedTitle,
                    content = cleanedContent,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )
            loadDomainProfile(parent)
        }
    }

    override suspend fun updateMemoryItem(
        memoryId: Long,
        category: MemoryCategory,
        title: String,
        content: String
    ): Result<UserProfile> = withContext(ioDispatcher) {
        runCatching {
            val now = System.currentTimeMillis()
            val parent = ensureProfileRow(now)
            if (!parent.memoryEnabled) {
                throw IllegalStateException("Memory is paused. Enable memory to edit items.")
            }
            val existing = profileDao.getMemoryItemById(memoryId)
                ?: throw IllegalArgumentException("Memory item not found.")
            val (cleanedTitle, cleanedContent) = ProfileValidator.validateMemoryItem(title, content)
                .getOrThrow()
            val guard = sensitiveDataGuard.inspect(cleanedTitle, cleanedContent)
            if (guard.verdict != SensitiveDataVerdict.SAFE) {
                throw IllegalArgumentException(guard.safeMessage)
            }
            val normalizedTitle = ProfileValidator.normalizeEntryKey(cleanedTitle)
            val duplicate = profileDao.findMemoryByNormalizedTitle(
                category = category,
                normalizedTitle = normalizedTitle
            )
            if (duplicate != null && duplicate.id != memoryId) {
                throw IllegalArgumentException("\"$cleanedTitle\" already exists in ${category.label}.")
            }
            profileDao.updateMemoryItem(
                existing.copy(
                    category = category,
                    title = cleanedTitle,
                    normalizedTitle = normalizedTitle,
                    content = cleanedContent,
                    updatedAtMillis = now
                )
            )
            loadDomainProfile(parent)
        }
    }

    override suspend fun deleteMemoryItem(memoryId: Long): Result<UserProfile> =
        withContext(ioDispatcher) {
            runCatching {
                profileDao.deleteMemoryItemById(memoryId)
                val parent = profileDao.getProfile() ?: return@runCatching UserProfile()
                loadDomainProfile(parent)
            }
        }

    override suspend fun clearAllMemories(): Result<UserProfile> =
        withContext(ioDispatcher) {
            runCatching {
                profileDao.clearAllMemoryItems()
                val parent = profileDao.getProfile() ?: return@runCatching UserProfile()
                loadDomainProfile(parent)
            }
        }

    private suspend fun ensureProfileRow(now: Long): UserProfileEntity {
        val existing = profileDao.getProfile()
        if (existing != null) return existing
        val created = UserProfileEntity(
            id = UserProfile.SINGLE_PROFILE_ID,
            createdAtMillis = now,
            updatedAtMillis = now
        )
        profileDao.upsert(created)
        return created
    }

    private suspend fun loadDomainProfile(entity: UserProfileEntity): UserProfile =
        sanitizePhotoReference(entity).toDomain(
            entries = profileDao.getEntries(),
            learningMethods = profileDao.getLearningMethods(),
            memoryItems = profileDao.getMemoryItems()
        )

    private fun sanitizePhotoReference(entity: UserProfileEntity): UserProfileEntity {
        val path = entity.photoPath ?: return entity
        return if (photoStorage.photoExists(path)) entity else entity.copy(photoPath = null)
    }
}

