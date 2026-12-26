package com.prem.tejas.domain.preferences

import com.prem.tejas.domain.model.AiPersonalizationPreferences
import com.prem.tejas.domain.model.AssistantPersonality
import com.prem.tejas.domain.model.CommunicationStyle
import com.prem.tejas.domain.model.LearningMethod
import com.prem.tejas.domain.model.LearningProfilePreferences
import com.prem.tejas.domain.model.ProactivityLevel
import com.prem.tejas.domain.model.ProfileEntry
import com.prem.tejas.domain.model.ProfileEntryCategory
import com.prem.tejas.domain.model.ProfileField
import com.prem.tejas.domain.model.ResponseLength
import com.prem.tejas.domain.model.TechnicalKnowledgeLevel
import com.prem.tejas.domain.model.UserProfile
import com.prem.tejas.domain.model.UserProfileDraft
import com.prem.tejas.domain.model.VoiceInteractionMode
import com.prem.tejas.domain.model.VoiceResponsePace
import com.prem.tejas.domain.repository.ProfileRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantPreferencesResolverTest {

    @Test
    fun `null profile resolves to safe defaults with language fallback`() {
        val resolved = AssistantPreferencesResolver.resolve(null)

        assertEquals("en", resolved.preferredLanguage.code)
        assertTrue(resolved.isLanguageFallback)
        assertEquals(CommunicationStyle.FRIENDLY, resolved.communicationStyle)
        assertEquals(AssistantPersonality.CALM_ADVISOR, resolved.personality)
        assertEquals(ResponseLength.BALANCED, resolved.responseLength)
        assertFalse(resolved.preferStepByStepExplanations)
        assertEquals(TechnicalKnowledgeLevel.INTERMEDIATE, resolved.technicalKnowledgeLevel)
        assertTrue(resolved.voicePolicy.isVoiceInputAllowed)
        assertFalse(resolved.voicePolicy.autoReadResponses)
        assertEquals(1.0f, resolved.voicePolicy.speechRateMultiplier)
        assertTrue(resolved.proactivityPolicy.allowUnsolicitedSuggestions)
        assertFalse(resolved.isPersonalizationConfigured)
    }

    @Test
    fun `text only mode overrides auto read and blocks voice input`() {
        val profile = UserProfile(
            aiPersonalization = AiPersonalizationPreferences(
                preferredLanguageCode = "hi",
                voiceInteractionMode = VoiceInteractionMode.TEXT_ONLY,
                voiceAutoReadResponses = true,
                voiceResponsePace = VoiceResponsePace.FAST
            )
        )

        val resolved = AssistantPreferencesResolver.resolve(profile)
        assertEquals("hi", resolved.preferredLanguage.code)
        assertFalse(resolved.isLanguageFallback)
        assertFalse(resolved.voicePolicy.isVoiceInputAllowed)
        assertFalse(resolved.voicePolicy.autoReadResponses)
        assertEquals(1.2f, resolved.voicePolicy.speechRateMultiplier)
    }

    @Test
    fun `voice pace and proactivity policies map accurately`() {
        val slowOnDemand = AssistantPreferencesResolver.resolve(
            UserProfile(
                aiPersonalization = AiPersonalizationPreferences(
                    voiceResponsePace = VoiceResponsePace.SLOW,
                    proactivityLevel = ProactivityLevel.ON_DEMAND
                )
            )
        )
        assertEquals(0.85f, slowOnDemand.voicePolicy.speechRateMultiplier)
        assertFalse(slowOnDemand.proactivityPolicy.allowUnsolicitedSuggestions)
        assertFalse(slowOnDemand.proactivityPolicy.allowContextualPrompts)
        assertFalse(slowOnDemand.proactivityPolicy.allowProactiveInsights)

        val proactive = AssistantPreferencesResolver.resolve(
            UserProfile(
                aiPersonalization = AiPersonalizationPreferences(
                    proactivityLevel = ProactivityLevel.PROACTIVE
                )
            )
        )
        assertTrue(proactive.proactivityPolicy.allowUnsolicitedSuggestions)
        assertTrue(proactive.proactivityPolicy.allowContextualPrompts)
        assertTrue(proactive.proactivityPolicy.allowProactiveInsights)
    }

    @Test
    fun `unsupported language falls back to english and directive preserves learning preferences`() {
        val profile = UserProfile(
            nickname = "Biku",
            aiPersonalization = AiPersonalizationPreferences(
                preferredLanguageCode = "xx-unsupported",
                communicationStyle = CommunicationStyle.DIRECT,
                personality = AssistantPersonality.ANALYTICAL_PARTNER,
                responseLength = ResponseLength.SHORT,
                preferStepByStepExplanations = true,
                technicalKnowledgeLevel = TechnicalKnowledgeLevel.ADVANCED
            ),
            learningPreferences = LearningProfilePreferences(
                entries = listOf(
                    ProfileEntry(1L, ProfileEntryCategory.LEARNING_SUBJECT, "Kotlin")
                ),
                preferredMethods = setOf(LearningMethod.PROJECT_BASED_LEARNING)
            )
        )

        val resolved = AssistantPreferencesResolver.resolve(profile)
        assertEquals("en", resolved.preferredLanguage.code)
        assertTrue(resolved.isLanguageFallback)
        assertEquals("Biku", resolved.userDisplayName)
        assertEquals(CommunicationStyle.DIRECT, resolved.responseDirective.communicationStyle)
        assertEquals(AssistantPersonality.ANALYTICAL_PARTNER, resolved.responseDirective.personality)
        assertEquals(ResponseLength.SHORT, resolved.responseDirective.responseLength)
        assertTrue(resolved.responseDirective.preferStepByStepExplanations)
        assertEquals(TechnicalKnowledgeLevel.ADVANCED, resolved.responseDirective.technicalKnowledgeLevel)
        assertEquals(listOf("Kotlin"), resolved.responseDirective.activeLearningSubjects)
        assertEquals(
            setOf(LearningMethod.PROJECT_BASED_LEARNING),
            resolved.responseDirective.preferredLearningMethods
        )
    }

    @Test
    fun `app preferences provider reacts to profile updates`() = runTest {
        val flow = MutableStateFlow<UserProfile?>(UserProfile())
        val fakeRepo = object : ProfileRepository {
            override fun observeProfile(): Flow<UserProfile?> = flow
            override suspend fun getProfile(): UserProfile? = flow.value
            override suspend fun saveProfile(draft: UserProfileDraft) = Result.success(UserProfile())
            override suspend fun saveProfilePhoto(sourceUriString: String) = Result.success(UserProfile())
            override suspend fun removeProfilePhoto() = Result.success(UserProfile())
            override suspend fun clearField(field: ProfileField) = Result.success(UserProfile())
            override suspend fun updateAiPersonalization(preferences: AiPersonalizationPreferences) =
                Result.success(UserProfile())
            override suspend fun clearAiPersonalization() = Result.success(UserProfile())
            override suspend fun addProfileEntry(category: ProfileEntryCategory, value: String) =
                Result.success(UserProfile())
            override suspend fun updateProfileEntry(entryId: Long, newValue: String) =
                Result.success(UserProfile())
            override suspend fun removeProfileEntry(entryId: Long) = Result.success(UserProfile())
            override suspend fun updateCareerOverview(currentProfession: String?, careerDirection: String?) =
                Result.success(UserProfile())
            override suspend fun toggleLearningMethod(method: LearningMethod) =
                Result.success(UserProfile())
            override suspend fun setMemoryEnabled(enabled: Boolean) = Result.success(UserProfile())
            override suspend fun setMemoryAutoExtractEnabled(enabled: Boolean) = Result.success(UserProfile())
            override suspend fun addMemoryItem(
                category: com.prem.tejas.domain.model.MemoryCategory,
                title: String,
                content: String
            ) = Result.success(UserProfile())
            override suspend fun updateMemoryItem(
                memoryId: Long,
                category: com.prem.tejas.domain.model.MemoryCategory,
                title: String,
                content: String
            ) = Result.success(UserProfile())
            override suspend fun deleteMemoryItem(memoryId: Long) = Result.success(UserProfile())
            override suspend fun clearAllMemories() = Result.success(UserProfile())
            override suspend fun deleteProfile() = Result.success(Unit)
        }

        val provider = ProfileAppPreferencesProvider(fakeRepo)
        assertEquals("en", provider.observeResolvedConfig().first().preferredLanguage.code)

        flow.value = UserProfile(
            aiPersonalization = AiPersonalizationPreferences(preferredLanguageCode = "de")
        )
        assertEquals("de", provider.observeResolvedConfig().first().preferredLanguage.code)
        assertEquals("de", provider.getResolvedConfig().preferredLanguage.code)
    }
}

