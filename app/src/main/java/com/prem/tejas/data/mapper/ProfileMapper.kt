package com.prem.tejas.data.mapper

import com.prem.tejas.data.local.entity.ProfileEntryEntity
import com.prem.tejas.data.local.entity.ProfileLearningMethodEntity
import com.prem.tejas.data.local.entity.ProfileMemoryEntity
import com.prem.tejas.data.local.entity.UserProfileEntity
import com.prem.tejas.domain.model.AiPersonalizationPreferences
import com.prem.tejas.domain.model.CareerProfilePreferences
import com.prem.tejas.domain.model.LearningProfilePreferences
import com.prem.tejas.domain.model.MemoryPrivacyState
import com.prem.tejas.domain.model.PersonalInterestsProfile
import com.prem.tejas.domain.model.ProfileEntry
import com.prem.tejas.domain.model.ProfileEntrySection
import com.prem.tejas.domain.model.ProfileMemoryItem
import com.prem.tejas.domain.model.UserProfile

fun ProfileEntryEntity.toDomain(): ProfileEntry = ProfileEntry(
    id = id,
    category = category,
    value = value,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis
)

fun ProfileMemoryEntity.toDomain(): ProfileMemoryItem = ProfileMemoryItem(
    id = id,
    category = category,
    title = title,
    content = content,
    approvalStatus = approvalStatus,
    sourceType = sourceType,
    sourceConversationId = sourceConversationId,
    sourceMessageId = sourceMessageId,
    confidence = confidence,
    tags = tags,
    expiresAtMillis = expiresAtMillis,
    supersededById = supersededById,
    lastUsedAtMillis = lastUsedAtMillis,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis
)

fun UserProfileEntity.toDomain(
    entries: List<ProfileEntryEntity> = emptyList(),
    learningMethods: List<ProfileLearningMethodEntity> = emptyList(),
    memoryItems: List<ProfileMemoryEntity> = emptyList()
): UserProfile {
    val domainEntries = entries.map { it.toDomain() }
    return UserProfile(
        id = id,
        fullName = fullName,
        nickname = nickname,
        photoPath = photoPath,
        dateOfBirth = dateOfBirth,
        gender = gender,
        location = location,
        occupation = occupation,
        aboutMe = aboutMe,
        email = email,
        phoneNumber = phoneNumber,
        aiPersonalization = AiPersonalizationPreferences(
            preferredLanguageCode = preferredLanguage,
            communicationStyle = communicationStyle,
            personality = assistantPersonality,
            responseLength = responseLength,
            preferStepByStepExplanations = preferStepByStep,
            technicalKnowledgeLevel = technicalKnowledgeLevel,
            voiceInteractionMode = voiceInteractionMode,
            voiceAutoReadResponses = voiceAutoReadResponses,
            voiceResponsePace = voiceResponsePace,
            proactivityLevel = proactivityLevel
        ),
        personalInterests = PersonalInterestsProfile(
            entries = domainEntries.filter { it.category.section == ProfileEntrySection.INTERESTS }
        ),
        careerPreferences = CareerProfilePreferences(
            currentProfession = occupation,
            careerDirection = careerDirection,
            entries = domainEntries.filter { it.category.section == ProfileEntrySection.CAREER }
        ),
        learningPreferences = LearningProfilePreferences(
            entries = domainEntries.filter { it.category.section == ProfileEntrySection.LEARNING },
            preferredMethods = learningMethods.map { it.method }.toSet()
        ),
        memoryState = MemoryPrivacyState(
            isMemoryEnabled = memoryEnabled,
            isAutoExtractEnabled = memoryAutoExtractEnabled,
            items = memoryItems.map { it.toDomain() }
        ),
        createdAtMillis = createdAtMillis,
        updatedAtMillis = updatedAtMillis
    )
}

fun UserProfile.toEntity(): UserProfileEntity = UserProfileEntity(
    id = id,
    fullName = fullName,
    nickname = nickname,
    photoPath = photoPath,
    dateOfBirth = dateOfBirth,
    gender = gender,
    location = location,
    occupation = occupation,
    aboutMe = aboutMe,
    email = email,
    phoneNumber = phoneNumber,
    preferredLanguage = aiPersonalization.preferredLanguageCode,
    communicationStyle = aiPersonalization.communicationStyle,
    assistantPersonality = aiPersonalization.personality,
    responseLength = aiPersonalization.responseLength,
    preferStepByStep = aiPersonalization.preferStepByStepExplanations,
    technicalKnowledgeLevel = aiPersonalization.technicalKnowledgeLevel,
    voiceInteractionMode = aiPersonalization.voiceInteractionMode,
    voiceAutoReadResponses = aiPersonalization.voiceAutoReadResponses,
    voiceResponsePace = aiPersonalization.voiceResponsePace,
    proactivityLevel = aiPersonalization.proactivityLevel,
    careerDirection = careerPreferences.careerDirection,
    memoryEnabled = memoryState.isMemoryEnabled,
    memoryAutoExtractEnabled = memoryState.isAutoExtractEnabled,
    createdAtMillis = createdAtMillis,
    updatedAtMillis = updatedAtMillis
)

