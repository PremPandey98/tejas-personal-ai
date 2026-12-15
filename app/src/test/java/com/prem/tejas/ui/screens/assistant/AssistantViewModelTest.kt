package com.prem.tejas.ui.screens.assistant

import com.prem.tejas.domain.model.AiPersonalizationPreferences
import com.prem.tejas.domain.model.AssistantPersonality
import com.prem.tejas.domain.model.CommunicationStyle
import com.prem.tejas.domain.model.ProactivityLevel
import com.prem.tejas.domain.model.ResolvedAssistantConfig
import com.prem.tejas.domain.model.ResponseLength
import com.prem.tejas.domain.model.TechnicalKnowledgeLevel
import com.prem.tejas.domain.model.UserProfile
import com.prem.tejas.domain.model.VoiceInteractionMode
import com.prem.tejas.domain.model.VoiceResponsePace
import com.prem.tejas.domain.preferences.AppPreferencesProvider
import com.prem.tejas.domain.preferences.AssistantPreferencesResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AssistantViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private class FakeAppPreferencesProvider(
        initial: UserProfile? = null
    ) : AppPreferencesProvider {
        private val flow = MutableStateFlow(AssistantPreferencesResolver.resolve(initial))

        fun emitProfile(profile: UserProfile?) {
            flow.value = AssistantPreferencesResolver.resolve(profile)
        }

        override fun observeResolvedConfig(): Flow<ResolvedAssistantConfig> = flow
        override suspend fun getResolvedConfig(): ResolvedAssistantConfig = flow.value
    }

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `assistant viewmodel reacts to live preference updates`() = runTest(testDispatcher) {
        val provider = FakeAppPreferencesProvider()
        val vm = AssistantViewModel(provider)
        advanceUntilIdle()

        assertTrue(vm.uiState.value.resolvedConfig.proactivityPolicy.allowUnsolicitedSuggestions)

        provider.emitProfile(
            UserProfile(
                aiPersonalization = AiPersonalizationPreferences(
                    preferredLanguageCode = "hi",
                    communicationStyle = CommunicationStyle.DIRECT,
                    personality = AssistantPersonality.ANALYTICAL_PARTNER,
                    responseLength = ResponseLength.SHORT,
                    preferStepByStepExplanations = true,
                    technicalKnowledgeLevel = TechnicalKnowledgeLevel.ADVANCED,
                    voiceInteractionMode = VoiceInteractionMode.TEXT_ONLY,
                    voiceAutoReadResponses = true,
                    voiceResponsePace = VoiceResponsePace.FAST,
                    proactivityLevel = ProactivityLevel.ON_DEMAND
                )
            )
        )
        advanceUntilIdle()

        val config = vm.uiState.value.resolvedConfig
        assertEquals("hi", config.preferredLanguage.code)
        assertEquals(CommunicationStyle.DIRECT, config.communicationStyle)
        assertFalse(config.voicePolicy.isVoiceInputAllowed)
        assertFalse(config.voicePolicy.autoReadResponses)
        assertFalse(config.proactivityPolicy.allowUnsolicitedSuggestions)
    }

    @Test
    fun `voice input respects text only mode and sendPrompt reflects active config`() = runTest(testDispatcher) {
        val provider = FakeAppPreferencesProvider(
            UserProfile(
                nickname = "Prem",
                aiPersonalization = AiPersonalizationPreferences(
                    preferredLanguageCode = "en",
                    communicationStyle = CommunicationStyle.PROFESSIONAL,
                    voiceInteractionMode = VoiceInteractionMode.TEXT_ONLY
                )
            )
        )
        val vm = AssistantViewModel(provider)
        advanceUntilIdle()

        val notices = mutableListOf<String>()
        val job = launch {
            val event = vm.events.first()
            if (event is AssistantUiEvent.ShowNotice) notices += event.message
        }
        vm.onVoiceInputRequested()
        advanceUntilIdle()
        job.cancel()

        assertEquals(listOf("Voice input is disabled in Text Only mode"), notices)

        vm.updateInputText("Explain Room migrations")
        vm.sendPrompt()
        val lastReply = vm.uiState.value.messages.last().text
        assertTrue(lastReply.contains("Prem"))
        assertTrue(lastReply.contains("Professional"))
        assertTrue(lastReply.contains("English"))
    }
}

