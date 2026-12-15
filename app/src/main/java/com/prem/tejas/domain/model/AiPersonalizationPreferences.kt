package com.prem.tejas.domain.model

/**
 * Extensible registry of preferred languages for TEJAS AI Personalization.
 * Stored by stable BCP-47 [code] so new languages can be added without a database migration.
 */
data class LanguageOption(
    val code: String,
    val displayName: String,
    val nativeName: String
)

object PreferredLanguageCatalog {
    val supportedLanguages: List<LanguageOption> = listOf(
        LanguageOption(code = "en", displayName = "English", nativeName = "English"),
        LanguageOption(code = "hi", displayName = "Hindi", nativeName = "हिन्दी"),
        LanguageOption(code = "hi-Latn", displayName = "Hinglish", nativeName = "Hinglish"),
        LanguageOption(code = "es", displayName = "Spanish", nativeName = "Español"),
        LanguageOption(code = "fr", displayName = "French", nativeName = "Français"),
        LanguageOption(code = "de", displayName = "German", nativeName = "Deutsch")
    )

    private val byCode: Map<String, LanguageOption> =
        supportedLanguages.associateBy { it.code.lowercase() }

    fun findByCode(code: String?): LanguageOption? {
        val normalized = code?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        return byCode[normalized]
    }

    fun isSupported(code: String?): Boolean = findByCode(code) != null
}

enum class CommunicationStyle(
    val label: String,
    val description: String
) {
    FRIENDLY(
        label = "Friendly",
        description = "Warm, approachable, and conversational"
    ),
    PROFESSIONAL(
        label = "Professional",
        description = "Polite, structured, and formal"
    ),
    CASUAL(
        label = "Casual",
        description = "Relaxed, natural, and everyday"
    ),
    DIRECT(
        label = "Direct",
        description = "Crisp, factual, and to the point"
    )
}

enum class AssistantPersonality(
    val label: String,
    val description: String
) {
    CALM_ADVISOR(
        label = "Calm Advisor",
        description = "Steady, thoughtful, and reassuring"
    ),
    ANALYTICAL_PARTNER(
        label = "Analytical Partner",
        description = "Logical, structured, and detail-oriented"
    ),
    ENCOURAGING_COACH(
        label = "Encouraging Coach",
        description = "Supportive, motivating, and action-focused"
    ),
    MINIMAL_COMPANION(
        label = "Minimal Companion",
        description = "Quiet, focused, and distraction-free"
    )
}

enum class ResponseLength(
    val label: String,
    val description: String
) {
    SHORT(
        label = "Short",
        description = "Quick summaries and key takeaways"
    ),
    BALANCED(
        label = "Balanced",
        description = "Clear answers with helpful context"
    ),
    DETAILED(
        label = "Detailed",
        description = "Thorough explanations and examples"
    )
}

enum class TechnicalKnowledgeLevel(
    val label: String,
    val description: String
) {
    BEGINNER(
        label = "Beginner",
        description = "Plain language without jargon"
    ),
    INTERMEDIATE(
        label = "Intermediate",
        description = "Everyday technical terms explained lightly"
    ),
    ADVANCED(
        label = "Advanced",
        description = "Deep technical depth and terminology"
    )
}

enum class VoiceInteractionMode(
    val label: String,
    val description: String
) {
    TEXT_AND_VOICE(
        label = "Text & Voice",
        description = "Use both typing and voice seamlessly"
    ),
    PUSH_TO_TALK(
        label = "Push to Talk",
        description = "Speak only when you tap the mic"
    ),
    HANDS_FREE(
        label = "Hands-Free",
        description = "Conversational flow when voice is active"
    ),
    TEXT_ONLY(
        label = "Text Only",
        description = "Keep voice output muted by default"
    )
}

enum class VoiceResponsePace(
    val label: String,
    val description: String
) {
    SLOW(
        label = "Slow",
        description = "Unhurried and easy to follow"
    ),
    NORMAL(
        label = "Normal",
        description = "Natural conversational pace"
    ),
    FAST(
        label = "Fast",
        description = "Brisk and efficient delivery"
    )
}

enum class ProactivityLevel(
    val label: String,
    val description: String
) {
    ON_DEMAND(
        label = "On-Demand",
        description = "Respond only when you ask"
    ),
    BALANCED(
        label = "Balanced",
        description = "Offer occasional helpful suggestions"
    ),
    PROACTIVE(
        label = "Proactive",
        description = "Surface timely reminders and next steps"
    )
}

/**
 * Local-only AI Personalization preferences (Profile P2).
 * All fields default to null so existing users are never assigned invented preferences.
 */
data class AiPersonalizationPreferences(
    val preferredLanguageCode: String? = null,
    val communicationStyle: CommunicationStyle? = null,
    val personality: AssistantPersonality? = null,
    val responseLength: ResponseLength? = null,
    val preferStepByStepExplanations: Boolean? = null,
    val technicalKnowledgeLevel: TechnicalKnowledgeLevel? = null,
    val voiceInteractionMode: VoiceInteractionMode? = null,
    val voiceAutoReadResponses: Boolean? = null,
    val voiceResponsePace: VoiceResponsePace? = null,
    val proactivityLevel: ProactivityLevel? = null
) {
    val isEmpty: Boolean
        get() = preferredLanguageCode.isNullOrBlank() &&
            communicationStyle == null &&
            personality == null &&
            responseLength == null &&
            preferStepByStepExplanations == null &&
            technicalKnowledgeLevel == null &&
            voiceInteractionMode == null &&
            voiceAutoReadResponses == null &&
            voiceResponsePace == null &&
            proactivityLevel == null
}

