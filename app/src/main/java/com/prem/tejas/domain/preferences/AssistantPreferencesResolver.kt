package com.prem.tejas.domain.preferences

import com.prem.tejas.domain.model.AssistantPersonality
import com.prem.tejas.domain.model.AssistantResponseDirective
import com.prem.tejas.domain.model.CommunicationStyle
import com.prem.tejas.domain.model.LanguageOption
import com.prem.tejas.domain.model.LearningProfilePreferences
import com.prem.tejas.domain.model.MemoryPrivacyState
import com.prem.tejas.domain.model.PreferredLanguageCatalog
import com.prem.tejas.domain.model.ProactivityLevel
import com.prem.tejas.domain.model.ProfileEntryCategory
import com.prem.tejas.domain.model.ResolvedAssistantConfig
import com.prem.tejas.domain.model.ResolvedProactivityPolicy
import com.prem.tejas.domain.model.ResolvedVoicePolicy
import com.prem.tejas.domain.model.ResponseLength
import com.prem.tejas.domain.model.TechnicalKnowledgeLevel
import com.prem.tejas.domain.model.UserProfile
import com.prem.tejas.domain.model.VoiceInteractionMode
import com.prem.tejas.domain.model.VoiceResponsePace

/**
 * Pure domain resolver that maps nullable persisted [UserProfile] preferences into a
 * consistent, conflict-free [ResolvedAssistantConfig].
 */
object AssistantPreferencesResolver {

    val DEFAULT_LANGUAGE: LanguageOption = PreferredLanguageCatalog.supportedLanguages.first()

    fun resolve(profile: UserProfile?): ResolvedAssistantConfig {
        val prefs = profile?.aiPersonalization

        val matchedLanguage = PreferredLanguageCatalog.findByCode(prefs?.preferredLanguageCode)
        val resolvedLanguage = matchedLanguage ?: DEFAULT_LANGUAGE
        val isLanguageFallback = matchedLanguage == null

        val style = prefs?.communicationStyle ?: CommunicationStyle.FRIENDLY
        val personality = prefs?.personality ?: AssistantPersonality.CALM_ADVISOR
        val length = prefs?.responseLength ?: ResponseLength.BALANCED
        val stepByStep = prefs?.preferStepByStepExplanations ?: false
        val techLevel = prefs?.technicalKnowledgeLevel ?: TechnicalKnowledgeLevel.INTERMEDIATE

        val voiceMode = prefs?.voiceInteractionMode ?: VoiceInteractionMode.TEXT_AND_VOICE
        val isVoiceInputAllowed = voiceMode != VoiceInteractionMode.TEXT_ONLY
        val autoRead = (prefs?.voiceAutoReadResponses == true) && isVoiceInputAllowed
        val pace = prefs?.voiceResponsePace ?: VoiceResponsePace.NORMAL
        val speechRate = when (pace) {
            VoiceResponsePace.SLOW -> 0.85f
            VoiceResponsePace.NORMAL -> 1.0f
            VoiceResponsePace.FAST -> 1.2f
        }
        val voicePolicy = ResolvedVoicePolicy(
            mode = voiceMode,
            isVoiceInputAllowed = isVoiceInputAllowed,
            autoReadResponses = autoRead,
            speechRateMultiplier = speechRate,
            pace = pace,
            requiresPushToTalk = voiceMode == VoiceInteractionMode.PUSH_TO_TALK,
            isHandsFreePreferred = voiceMode == VoiceInteractionMode.HANDS_FREE
        )

        val proactivityLevel = prefs?.proactivityLevel ?: ProactivityLevel.BALANCED
        val proactivityPolicy = when (proactivityLevel) {
            ProactivityLevel.ON_DEMAND -> ResolvedProactivityPolicy(
                level = proactivityLevel,
                allowUnsolicitedSuggestions = false,
                allowContextualPrompts = false,
                allowProactiveInsights = false
            )
            ProactivityLevel.BALANCED -> ResolvedProactivityPolicy(
                level = proactivityLevel,
                allowUnsolicitedSuggestions = true,
                allowContextualPrompts = true,
                allowProactiveInsights = false
            )
            ProactivityLevel.PROACTIVE -> ResolvedProactivityPolicy(
                level = proactivityLevel,
                allowUnsolicitedSuggestions = true,
                allowContextualPrompts = true,
                allowProactiveInsights = true
            )
        }

        val learning = profile?.learningPreferences ?: LearningProfilePreferences()
        val memory = profile?.memoryState ?: MemoryPrivacyState()
        val displayName = profile?.nickname?.takeIf { it.isNotBlank() }
            ?: profile?.fullName?.takeIf { it.isNotBlank() }

        val directive = AssistantResponseDirective(
            languageCode = resolvedLanguage.code,
            languageDisplayName = resolvedLanguage.displayName,
            communicationStyle = style,
            personality = personality,
            responseLength = length,
            preferStepByStepExplanations = stepByStep,
            technicalKnowledgeLevel = techLevel,
            preferredLearningMethods = learning.preferredMethods,
            activeLearningSubjects = learning.entriesFor(ProfileEntryCategory.LEARNING_SUBJECT)
                .map { it.value }
        )

        val isConfigured = prefs != null && !prefs.isEmpty

        return ResolvedAssistantConfig(
            preferredLanguage = resolvedLanguage,
            isLanguageFallback = isLanguageFallback,
            communicationStyle = style,
            personality = personality,
            responseLength = length,
            preferStepByStepExplanations = stepByStep,
            technicalKnowledgeLevel = techLevel,
            voicePolicy = voicePolicy,
            proactivityPolicy = proactivityPolicy,
            learningPreferences = learning,
            memoryPrivacy = memory,
            userDisplayName = displayName,
            isPersonalizationConfigured = isConfigured,
            responseDirective = directive
        )
    }
}

