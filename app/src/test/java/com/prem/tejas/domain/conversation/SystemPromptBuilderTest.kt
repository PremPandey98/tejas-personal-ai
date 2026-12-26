package com.prem.tejas.domain.conversation

import com.prem.tejas.domain.model.AiPersonalizationPreferences
import com.prem.tejas.domain.model.AssistantPersonality
import com.prem.tejas.domain.model.CommunicationStyle
import com.prem.tejas.domain.model.ProactivityLevel
import com.prem.tejas.domain.model.ResponseLength
import com.prem.tejas.domain.model.TechnicalKnowledgeLevel
import com.prem.tejas.domain.model.UserProfile
import com.prem.tejas.domain.model.VoiceInteractionMode
import com.prem.tejas.domain.model.VoiceResponsePace
import com.prem.tejas.domain.preferences.AssistantPreferencesResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemPromptBuilderTest {

    private val builder = SystemPromptBuilder()

    @Test
    fun build_withDefaultProfile_containsBaseIdentityTruthfulnessAndSafeDefaults() {
        val config = AssistantPreferencesResolver.resolve(null)
        val prompt = builder.build(config)

        assertTrue(prompt.contains("TEJAS"))
        assertTrue(prompt.contains("offline personal AI assistant"))
        assertTrue(prompt.contains("Never claim to have performed actions"))
        assertTrue(prompt.contains("Reply in English"))
        assertTrue(prompt.contains("Warm, approachable"))
        assertTrue(prompt.contains("Calm, thoughtful"))
        assertTrue(prompt.contains("concise, helpful context"))
        assertTrue(prompt.contains("common technical terms"))
        assertFalse("Step-by-step should be omitted when false", prompt.contains("step-by-step"))
    }

    @Test
    fun build_reflectsAllTextPersonalizationPreferences() {
        val profile = UserProfile(
            fullName = "Secret Full Name",
            nickname = "SecretNick",
            email = "secret@example.com",
            phoneNumber = "9999999999",
            location = "Secret City",
            aiPersonalization = AiPersonalizationPreferences(
                preferredLanguageCode = "hi-Latn",
                communicationStyle = CommunicationStyle.DIRECT,
                personality = AssistantPersonality.ANALYTICAL_PARTNER,
                responseLength = ResponseLength.SHORT,
                preferStepByStepExplanations = true,
                technicalKnowledgeLevel = TechnicalKnowledgeLevel.ADVANCED,
                voiceInteractionMode = VoiceInteractionMode.HANDS_FREE,
                voiceAutoReadResponses = true,
                voiceResponsePace = VoiceResponsePace.FAST,
                proactivityLevel = ProactivityLevel.PROACTIVE
            )
        )
        val config = AssistantPreferencesResolver.resolve(profile)
        val prompt = builder.build(config)

        assertTrue(prompt.contains("Hinglish"))
        assertTrue(prompt.contains("Crisp, factual"))
        assertTrue(prompt.contains("analytical partner"))
        assertTrue(prompt.contains("brief with key takeaways"))
        assertTrue(prompt.contains("step-by-step"))
        assertTrue(prompt.contains("precise technical terminology"))

        // Voice preferences must NOT leak into text LLM prompt
        assertFalse(prompt.contains("Hands-Free", ignoreCase = true))
        assertFalse(prompt.contains("auto-read", ignoreCase = true))
        assertFalse(prompt.contains("speech", ignoreCase = true))
        assertFalse(prompt.contains("Fast", ignoreCase = true))

        // Sensitive / unrelated profile data must NOT leak into system prompt
        assertFalse(prompt.contains("Secret Full Name"))
        assertFalse(prompt.contains("SecretNick"))
        assertFalse(prompt.contains("secret@example.com"))
        assertFalse(prompt.contains("9999999999"))
        assertFalse(prompt.contains("Secret City"))

        // Internal enum names must not leak
        assertFalse(prompt.contains("ANALYTICAL_PARTNER"))
        assertFalse(prompt.contains("TECHNICAL_KNOWLEDGE_LEVEL"))
    }

    @Test
    fun build_isDeterministicAndReflectsLanguageChange() {
        val enConfig = AssistantPreferencesResolver.resolve(
            UserProfile(aiPersonalization = AiPersonalizationPreferences(preferredLanguageCode = "en"))
        )
        val hiConfig = AssistantPreferencesResolver.resolve(
            UserProfile(aiPersonalization = AiPersonalizationPreferences(preferredLanguageCode = "hi"))
        )

        val en1 = builder.build(enConfig)
        val en2 = builder.build(enConfig)
        val hi = builder.build(hiConfig)

        assertEquals(en1, en2)
        assertTrue(en1.contains("Reply in English"))
        assertFalse(en1.contains("never in English"))
        assertTrue(hi.contains("Reply in Hindi"))
        assertTrue(hi.contains("even if the user writes in another language"))
        assertTrue(hi.contains("Write your entire response in Hindi"))
    }

    @Test
    fun build_allEnumCombinationsProduceNonEmptyPromptWithoutContradictions() {
        for (style in CommunicationStyle.entries) {
            for (length in ResponseLength.entries) {
                for (level in TechnicalKnowledgeLevel.entries) {
                    val config = AssistantPreferencesResolver.resolve(
                        UserProfile(
                            aiPersonalization = AiPersonalizationPreferences(
                                communicationStyle = style,
                                responseLength = length,
                                technicalKnowledgeLevel = level,
                                preferStepByStepExplanations = true
                            )
                        )
                    )
                    val prompt = builder.build(config)
                    assertTrue(prompt.isNotBlank())
                    assertTrue(prompt.length < 1100)
                }
            }
        }
    }

    @Test
    fun build_reflectsAllProactivityLevelsWithoutDuplication() {
        val onDemand = builder.build(
            AssistantPreferencesResolver.resolve(
                UserProfile(aiPersonalization = AiPersonalizationPreferences(proactivityLevel = ProactivityLevel.ON_DEMAND))
            )
        )
        val balanced = builder.build(
            AssistantPreferencesResolver.resolve(
                UserProfile(aiPersonalization = AiPersonalizationPreferences(proactivityLevel = ProactivityLevel.BALANCED))
            )
        )
        val proactive = builder.build(
            AssistantPreferencesResolver.resolve(
                UserProfile(aiPersonalization = AiPersonalizationPreferences(proactivityLevel = ProactivityLevel.PROACTIVE))
            )
        )

        assertTrue(onDemand.contains("without unsolicited follow-up suggestions"))
        assertTrue(balanced.contains("brief relevant follow-up only when clearly helpful"))
        assertTrue(proactive.contains("suggest helpful related next steps"))
        assertEquals(1, onDemand.split("- Proactivity:").size - 1)
    }

    @Test
    fun build_invalidLanguageCodeFallsBackSafelyToEnglish() {
        val config = AssistantPreferencesResolver.resolve(
            UserProfile(
                aiPersonalization = AiPersonalizationPreferences(preferredLanguageCode = "xx-INVALID")
            )
        )
        assertTrue(config.isLanguageFallback)
        val prompt = builder.build(config)
        assertTrue(prompt.contains("Reply in English."))
        assertFalse(prompt.contains("xx-INVALID"))
    }

    @Test
    fun build_placesSingleLanguageDirectiveAtEndForAllSupportedLanguages() {
        for (code in listOf("en", "hi", "hi-Latn", "es", "fr", "de")) {
            val config = AssistantPreferencesResolver.resolve(
                UserProfile(aiPersonalization = AiPersonalizationPreferences(preferredLanguageCode = code))
            )
            val prompt = builder.build(config)
            assertEquals(
                "Language directive must appear exactly once for $code",
                1,
                prompt.split("Response language:").size - 1
            )
            assertFalse(
                "Duplicate bullet language line must not be present for $code",
                prompt.contains("- Language:")
            )
            assertTrue(
                "Language directive must be the final line for $code",
                prompt.lines().last().startsWith("Response language:")
            )
            assertTrue(
                "Cross-language rule must be present for $code",
                prompt.contains("even if the user writes in another language")
            )
        }
    }
}

