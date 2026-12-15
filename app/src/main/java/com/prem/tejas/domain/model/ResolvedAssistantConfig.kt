package com.prem.tejas.domain.model

/**
 * Resolved, conflict-free voice interaction policy derived from P2 preferences.
 * Consumed by Assistant UI now and by the Voice Intelligence engine when implemented.
 */
data class ResolvedVoicePolicy(
    val mode: VoiceInteractionMode = VoiceInteractionMode.TEXT_AND_VOICE,
    val isVoiceInputAllowed: Boolean = true,
    val autoReadResponses: Boolean = false,
    val speechRateMultiplier: Float = 1.0f,
    val pace: VoiceResponsePace = VoiceResponsePace.NORMAL,
    val requiresPushToTalk: Boolean = false,
    val isHandsFreePreferred: Boolean = false
)

/**
 * Centralized proactivity policy governing unsolicited suggestions and contextual prompts.
 */
data class ResolvedProactivityPolicy(
    val level: ProactivityLevel = ProactivityLevel.BALANCED,
    val allowUnsolicitedSuggestions: Boolean = true,
    val allowContextualPrompts: Boolean = true,
    val allowProactiveInsights: Boolean = false
)

/**
 * Structured configuration contract ready for future Local AI Intelligence engines.
 */
data class AssistantResponseDirective(
    val languageCode: String,
    val languageDisplayName: String,
    val communicationStyle: CommunicationStyle,
    val personality: AssistantPersonality,
    val responseLength: ResponseLength,
    val preferStepByStepExplanations: Boolean,
    val technicalKnowledgeLevel: TechnicalKnowledgeLevel,
    val preferredLearningMethods: Set<LearningMethod>,
    val activeLearningSubjects: List<String>
)

/**
 * Single resolved source of truth for all TEJAS app-wide personalization preferences (P1–P4).
 */
data class ResolvedAssistantConfig(
    val preferredLanguage: LanguageOption,
    val isLanguageFallback: Boolean,
    val communicationStyle: CommunicationStyle,
    val personality: AssistantPersonality,
    val responseLength: ResponseLength,
    val preferStepByStepExplanations: Boolean,
    val technicalKnowledgeLevel: TechnicalKnowledgeLevel,
    val voicePolicy: ResolvedVoicePolicy,
    val proactivityPolicy: ResolvedProactivityPolicy,
    val learningPreferences: LearningProfilePreferences,
    val memoryPrivacy: MemoryPrivacyState,
    val userDisplayName: String?,
    val isPersonalizationConfigured: Boolean,
    val responseDirective: AssistantResponseDirective
)

