package com.prem.tejas.ui.screens.assistant

import androidx.compose.runtime.Immutable
import com.prem.tejas.ai.modelmanager.domain.model.ActivationState
import com.prem.tejas.ai.modelmanager.domain.model.ActiveModelSnapshot
import com.prem.tejas.ai.runtime.RuntimeState
import com.prem.tejas.domain.conversation.GenerationState
import com.prem.tejas.domain.knowledge.KnowledgeCitation
import com.prem.tejas.domain.knowledge.KnowledgeCitationTarget
import com.prem.tejas.domain.memory.MemoryConfirmationState
import com.prem.tejas.domain.memory.PendingMemoryConfirmation
import com.prem.tejas.domain.model.ChatMessageRole
import com.prem.tejas.domain.model.ChatMessageStatus
import com.prem.tejas.domain.model.ConversationSummary
import com.prem.tejas.domain.model.ResolvedAssistantConfig
import com.prem.tejas.domain.preferences.AssistantPreferencesResolver

enum class AssistantScreenStatus {
    INITIAL_LOADING,
    EMPTY,
    READY,
    ERROR
}

sealed interface AssistantModelAvailability {
    data object NoModelSelected : AssistantModelAvailability

    data class NotLoaded(
        val modelId: String,
        val displayName: String
    ) : AssistantModelAvailability

    data class Loading(
        val displayName: String?
    ) : AssistantModelAvailability

    data class Ready(
        val modelId: String,
        val displayName: String,
        val contextLength: Int
    ) : AssistantModelAvailability

    data class Unavailable(
        val title: String,
        val message: String
    ) : AssistantModelAvailability

    companion object {
        fun fromSnapshot(snapshot: ActiveModelSnapshot): AssistantModelAvailability {
            val activation = snapshot.activationState
            if (activation is ActivationState.Switching) {
                val label = snapshot.preferredModel?.displayName ?: snapshot.residentModel?.displayName
                return Loading(displayName = label)
            }
            if (activation is ActivationState.Failed) {
                return Unavailable(
                    title = activation.error.title,
                    message = activation.error.message
                )
            }

            val rt = snapshot.runtimeState
            val resident = snapshot.residentModel
            return when {
                rt is RuntimeState.Initializing -> {
                    Loading(displayName = resident?.displayName ?: snapshot.preferredModel?.displayName)
                }
                resident != null && (
                    rt is RuntimeState.Ready ||
                        rt is RuntimeState.Generating ||
                        rt is RuntimeState.Cancelling
                    ) -> {
                    val ctxLen = (rt as? RuntimeState.Ready)?.modelInfo?.contextLength ?: 0
                    Ready(
                        modelId = resident.modelId,
                        displayName = resident.displayName,
                        contextLength = ctxLen
                    )
                }
                rt is RuntimeState.Error -> {
                    Unavailable(
                        title = "Model unavailable",
                        message = rt.error.message
                    )
                }
                snapshot.preferredModel != null -> {
                    NotLoaded(
                        modelId = snapshot.preferredModel!!.modelId,
                        displayName = snapshot.preferredModel!!.displayName
                    )
                }
                else -> NoModelSelected
            }
        }
    }
}

@Immutable
data class AssistantUiMessage(
    val id: Long,
    val role: ChatMessageRole,
    val content: String,
    val status: ChatMessageStatus,
    val modelId: String? = null,
    val errorMessage: String? = null,
    val promptTokens: Int? = null,
    val generatedTokens: Int? = null,
    val durationMs: Long? = null,
    val createdAtMillis: Long = 0L,
    val isStreamingOverlay: Boolean = false,
    val citations: List<KnowledgeCitation> = emptyList()
)

@Immutable
data class AssistantUiState(
    val status: AssistantScreenStatus = AssistantScreenStatus.INITIAL_LOADING,
    val conversationId: Long? = null,
    val conversationTitle: String = "New conversation",
    val conversations: List<ConversationSummary> = emptyList(),
    val historySearchQuery: String = "",
    val messages: List<AssistantUiMessage> = emptyList(),
    val inputText: String = "",
    val generationState: GenerationState = GenerationState.Idle,
    val memoryConfirmationState: MemoryConfirmationState = MemoryConfirmationState.Idle,
    val modelAvailability: AssistantModelAvailability = AssistantModelAvailability.NoModelSelected,
    val resolvedConfig: ResolvedAssistantConfig = AssistantPreferencesResolver.resolve(null),
    val uiError: String? = null
) {
    val isConversationSelected: Boolean get() = conversationId != null
    val isLoading: Boolean get() = status == AssistantScreenStatus.INITIAL_LOADING
    val isEmpty: Boolean get() = messages.isEmpty()

    val pendingMemoryConfirmation: PendingMemoryConfirmation?
        get() = (memoryConfirmationState as? MemoryConfirmationState.AwaitingConfirmation)
            ?.pending
            ?.takeIf { it.conversationId == conversationId }

    val filteredConversations: List<ConversationSummary>
        get() {
            val q = historySearchQuery.trim()
            if (q.isEmpty()) return conversations
            return conversations.filter { summary ->
                summary.title.contains(q, ignoreCase = true) ||
                    summary.lastMessagePreview?.contains(q, ignoreCase = true) == true ||
                    summary.modelDisplayName?.contains(q, ignoreCase = true) == true
            }
        }

    val activeGenerationConversationId: Long?
        get() = when (val st = generationState) {
            is GenerationState.Preparing -> st.conversationId
            is GenerationState.Generating -> st.conversationId
            is GenerationState.Cancelling -> st.conversationId
            else -> null
        }

    fun isConversationGenerating(targetConversationId: Long): Boolean =
        activeGenerationConversationId == targetConversationId

    val isPreparing: Boolean get() = generationState is GenerationState.Preparing
    val isGenerating: Boolean
        get() = generationState is GenerationState.Preparing ||
            generationState is GenerationState.Generating ||
            generationState is GenerationState.Cancelling

    val canCancelGeneration: Boolean
        get() = generationState is GenerationState.Preparing ||
            generationState is GenerationState.Generating

    val activeAssistantMessageId: Long?
        get() = when (val st = generationState) {
            is GenerationState.Generating -> st.assistantMessageId
            is GenerationState.Cancelling -> st.assistantMessageId
            else -> null
        }

    val streamingContent: String?
        get() = when (val st = generationState) {
            is GenerationState.Generating -> st.content
            is GenerationState.Cancelling -> st.partialContent
            else -> null
        }

    val generatedTokenCount: Int?
        get() = when (val st = generationState) {
            is GenerationState.Completed -> st.generatedTokens
            else -> null
        }

    val activeModelDisplayName: String?
        get() = when (val avail = modelAvailability) {
            is AssistantModelAvailability.Ready -> avail.displayName
            is AssistantModelAvailability.NotLoaded -> avail.displayName
            is AssistantModelAvailability.Loading -> avail.displayName
            else -> null
        }

    val canSendMessage: Boolean
        get() = !isGenerating &&
            inputText.isNotBlank() &&
            (modelAvailability is AssistantModelAvailability.Ready || pendingMemoryConfirmation != null)

    val canRetryLastTurn: Boolean
        get() {
            if (isGenerating || modelAvailability !is AssistantModelAvailability.Ready) return false
            val last = messages.lastOrNull() ?: return false
            return last.role == ChatMessageRole.ASSISTANT &&
                (last.status == ChatMessageStatus.ERROR ||
                    last.status == ChatMessageStatus.CANCELLED ||
                    last.status == ChatMessageStatus.INTERRUPTED) &&
                messages.any { it.role == ChatMessageRole.USER }
        }
}

sealed interface AssistantUiEvent {
    data class ShowNotice(val message: String) : AssistantUiEvent
    data class OpenCitationTarget(val target: KnowledgeCitationTarget) : AssistantUiEvent
}

