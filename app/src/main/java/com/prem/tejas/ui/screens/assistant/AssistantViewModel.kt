package com.prem.tejas.ui.screens.assistant

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prem.tejas.domain.model.ResolvedAssistantConfig
import com.prem.tejas.domain.preferences.AppPreferencesProvider
import com.prem.tejas.domain.preferences.AssistantPreferencesResolver
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class AssistantUiState(
    val messages: List<AssistantMessage> = AssistantSampleData.initialMessages,
    val inputText: String = "",
    val resolvedConfig: ResolvedAssistantConfig = AssistantPreferencesResolver.resolve(null)
)

sealed interface AssistantUiEvent {
    data class ShowNotice(val message: String) : AssistantUiEvent
}

@HiltViewModel
class AssistantViewModel @Inject constructor(
    private val appPreferencesProvider: AppPreferencesProvider
) : ViewModel() {

    private val _uiState = MutableStateFlow(AssistantUiState())
    val uiState: StateFlow<AssistantUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<AssistantUiEvent>()
    val events: SharedFlow<AssistantUiEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            appPreferencesProvider.observeResolvedConfig()
                .catch { /* keep default resolved config on read error */ }
                .collect { config ->
                    _uiState.update { it.copy(resolvedConfig = config) }
                }
        }
    }

    fun updateInputText(text: String) {
        _uiState.update { it.copy(inputText = text) }
    }

    fun startNewConversation() {
        _uiState.update { it.copy(messages = emptyList()) }
        viewModelScope.launch {
            _events.emit(AssistantUiEvent.ShowNotice("Started a new preview conversation"))
        }
    }

    fun onVoiceInputRequested() {
        val voice = _uiState.value.resolvedConfig.voicePolicy
        viewModelScope.launch {
            if (!voice.isVoiceInputAllowed) {
                _events.emit(
                    AssistantUiEvent.ShowNotice("Voice input is disabled in Text Only mode")
                )
            } else {
                _events.emit(
                    AssistantUiEvent.ShowNotice(
                        "Voice engine not connected yet (${voice.mode.label})"
                    )
                )
            }
        }
    }

    fun sendPrompt(prompt: String = _uiState.value.inputText) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) return
        val currentState = _uiState.value
        val config = currentState.resolvedConfig
        val nextId = currentState.messages.size + 1

        val userMsg = AssistantMessage(
            id = "u_$nextId",
            text = trimmed,
            isUser = true,
            timestamp = "Now"
        )

        val directive = config.responseDirective
        val greeting = config.userDisplayName?.let { " ($it)" }.orEmpty()
        val languageNote = if (config.isLanguageFallback) {
            "${directive.languageDisplayName} (default)"
        } else {
            directive.languageDisplayName
        }
        val stepNote = if (directive.preferStepByStepExplanations) "Step-by-step ON" else "Step-by-step OFF"
        val voiceNote = if (config.voicePolicy.autoReadResponses) {
            "Auto-read ON (${config.voicePolicy.pace.label} ${config.voicePolicy.speechRateMultiplier}x)"
        } else {
            "Auto-read OFF (${config.voicePolicy.mode.label})"
        }

        val demoReply = AssistantMessage(
            id = "a_$nextId",
            text = "[Preview$greeting] Received \"$trimmed\". Active config: $languageNote · " +
                "${directive.communicationStyle.label} · ${directive.personality.label} · " +
                "${directive.responseLength.label} · ${directive.technicalKnowledgeLevel.label} · " +
                "$stepNote · $voiceNote. Local AI & Voice engines are not connected yet.",
            isUser = false,
            timestamp = "Now",
            isDemo = true
        )

        _uiState.update { state ->
            state.copy(
                messages = state.messages + userMsg + demoReply,
                inputText = if (prompt == state.inputText) "" else state.inputText
            )
        }
    }
}

