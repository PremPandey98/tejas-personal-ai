package com.prem.tejas.ui.screens.assistant

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prem.tejas.domain.conversation.GenerationState
import com.prem.tejas.domain.knowledge.KnowledgeCitation
import com.prem.tejas.domain.knowledge.KnowledgeCitationTarget
import com.prem.tejas.domain.model.ChatMessageRole
import com.prem.tejas.domain.model.ChatMessageStatus
import com.prem.tejas.ui.screens.assistant.components.AssistantChatHeader
import com.prem.tejas.ui.screens.assistant.components.AssistantMessageBubble
import com.prem.tejas.ui.screens.assistant.components.AssistantMessageComposer
import com.prem.tejas.ui.screens.assistant.components.AssistantWelcomeContent
import com.prem.tejas.ui.screens.assistant.components.ConversationHistorySheet
import com.prem.tejas.ui.screens.assistant.components.PreparingIndicatorRow
import com.prem.tejas.ui.screens.assistant.components.ScrollToBottomButton
import com.prem.tejas.ui.screens.assistant.components.SmartScrollController
import com.prem.tejas.ui.screens.assistant.components.UserMessageBubble
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme
import com.prem.tejas.ui.theme.TejasThemeMode
import kotlinx.coroutines.launch

@Composable
fun AssistantScreen(
    onShowNotice: (String) -> Unit = {},
    activeModelLabel: String? = null,
    homeEntryToken: Long = 0L,
    onOpenModelManager: () -> Unit = {},
    onOpenCitationTarget: (KnowledgeCitationTarget) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: AssistantViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val clipboardManager = LocalClipboardManager.current
    var showHistorySheet by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(homeEntryToken) {
        if (homeEntryToken > 0L) {
            viewModel.onHomeEntry(homeEntryToken)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is AssistantUiEvent.ShowNotice -> onShowNotice(event.message)
                is AssistantUiEvent.OpenCitationTarget -> onOpenCitationTarget(event.target)
            }
        }
    }

    AssistantScreenContent(
        uiState = uiState,
        activeModelLabel = activeModelLabel,
        onInputChange = viewModel::updateInputText,
        onSend = { viewModel.sendMessage() },
        onSuggestionClick = { suggestion ->
            if (uiState.modelAvailability is AssistantModelAvailability.Ready) {
                viewModel.sendMessage(suggestion)
            } else {
                viewModel.updateInputText(suggestion)
            }
        },
        onCancelGeneration = viewModel::cancelGeneration,
        onRetryLastTurn = viewModel::retryLastMessage,
        onNewConversation = viewModel::startNewConversation,
        onOpenHistory = { showHistorySheet = true },
        onOpenModelManager = onOpenModelManager,
        onMicClick = viewModel::onVoiceInputRequested,
        onCopyMessage = { text ->
            clipboardManager.setText(AnnotatedString(text))
            onShowNotice("Copied to clipboard")
        },
        onConfirmMemory = viewModel::confirmPendingMemory,
        onCancelMemory = viewModel::cancelPendingMemory,
        onCitationClick = viewModel::onCitationClick,
        onDismissError = viewModel::clearUiError,
        modifier = modifier
    )

    if (showHistorySheet) {
        ConversationHistorySheet(
            conversations = uiState.filteredConversations,
            selectedConversationId = uiState.conversationId,
            activeGenerationConversationId = uiState.activeGenerationConversationId,
            searchQuery = uiState.historySearchQuery,
            isLoading = uiState.isLoading,
            onSearchQueryChange = viewModel::searchConversations,
            onClearSearch = viewModel::clearHistorySearch,
            onSelectConversation = viewModel::selectConversation,
            onNewConversation = viewModel::startNewConversation,
            onRenameConversation = viewModel::renameConversation,
            onTogglePin = viewModel::toggleConversationPin,
            onDeleteConversation = viewModel::deleteConversation,
            onDismiss = {
                showHistorySheet = false
                viewModel.clearHistorySearch()
            }
        )
    }
}

@Composable
fun AssistantScreenContent(
    uiState: AssistantUiState,
    activeModelLabel: String?,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onSuggestionClick: (String) -> Unit,
    onCancelGeneration: () -> Unit,
    onRetryLastTurn: () -> Unit,
    onNewConversation: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenModelManager: () -> Unit,
    onMicClick: () -> Unit,
    onCopyMessage: (String) -> Unit,
    onConfirmMemory: () -> Unit = {},
    onCancelMemory: () -> Unit = {},
    onCitationClick: (KnowledgeCitation) -> Unit = {},
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    // Isolate scroll state and auto-follow controller per conversation so switching chats never leaks position.
    val listState = remember(uiState.conversationId) { LazyListState() }
    val scrollController = remember(uiState.conversationId) { SmartScrollController(initialAutoFollow = true) }
    val coroutineScope = rememberCoroutineScope()

    val isAtBottom by remember(listState) {
        derivedStateOf {
            !listState.canScrollForward
        }
    }

    LaunchedEffect(listState, listState.isScrollInProgress, isAtBottom) {
        scrollController.onScrollStateChanged(
            isUserScrolling = listState.isScrollInProgress,
            isAtBottom = isAtBottom
        )
    }

    val lastMessageId = uiState.messages.lastOrNull()?.id
    val lastMessageLength = uiState.messages.lastOrNull()?.content?.length ?: 0

    // Scroll to the latest message on initial load or when new messages arrive if auto-follow is active.
    LaunchedEffect(uiState.conversationId, uiState.messages.size) {
        if (scrollController.shouldFollowUpdate(uiState.messages.isNotEmpty())) {
            listState.scrollToItem(index = uiState.messages.lastIndex, scrollOffset = Int.MAX_VALUE)
        }
    }

    // Keep following streaming output ONLY while auto-follow is enabled (never yank reading position).
    LaunchedEffect(lastMessageId, lastMessageLength, uiState.isGenerating) {
        if (uiState.isGenerating && scrollController.shouldFollowUpdate(uiState.messages.isNotEmpty())) {
            listState.scrollToItem(index = uiState.messages.lastIndex, scrollOffset = Int.MAX_VALUE)
        }
    }

    val showScrollToBottom by remember(listState, uiState.messages.size) {
        derivedStateOf {
            scrollController.shouldShowScrollToBottomButton(
                hasMessages = uiState.messages.isNotEmpty(),
                isAtBottom = !listState.canScrollForward
            )
        }
    }

    val composerPlaceholder = when (uiState.modelAvailability) {
        is AssistantModelAvailability.Ready -> "Message TEJAS…"
        is AssistantModelAvailability.Loading -> "Loading model…"
        is AssistantModelAvailability.NotLoaded -> "Load a model to reply…"
        is AssistantModelAvailability.Unavailable -> "Model unavailable…"
        AssistantModelAvailability.NoModelSelected -> "Select a model in AI Models…"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = TejasSpacing.screenHorizontal)
    ) {
        AssistantChatHeader(
            title = uiState.conversationTitle,
            modelAvailability = uiState.modelAvailability,
            fallbackModelLabel = activeModelLabel,
            onOpenHistory = onOpenHistory,
            onOpenModelManager = onOpenModelManager,
            onNewConversation = onNewConversation
        )

        val bannerError = uiState.uiError
        if (bannerError != null) {
            AssistantErrorBanner(
                message = bannerError,
                onDismiss = onDismissError,
                modifier = Modifier.padding(bottom = TejasSpacing.xs)
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when {
                uiState.isLoading -> {
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = colors.accentPrimary
                        )
                        Spacer(modifier = Modifier.width(TejasSpacing.sm))
                        Text(
                            text = "Loading conversation…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                    }
                }
                uiState.messages.isEmpty() -> {
                    AssistantWelcomeContent(
                        modelAvailability = uiState.modelAvailability,
                        showSuggestedPrompts = uiState.resolvedConfig.proactivityPolicy.allowUnsolicitedSuggestions,
                        onSuggestionClick = onSuggestionClick,
                        onOpenModelManager = onOpenModelManager,
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                    )
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            top = TejasSpacing.sm,
                            bottom = TejasSpacing.lg
                        ),
                        verticalArrangement = Arrangement.spacedBy(TejasSpacing.lg)
                    ) {
                        items(
                            items = uiState.messages,
                            key = { it.id }
                        ) { message ->
                            if (message.role == ChatMessageRole.USER) {
                                UserMessageBubble(
                                    message = message,
                                    onCopy = onCopyMessage
                                )
                            } else {
                                val isLastMessage = message.id == lastMessageId
                                val isActivelyStreaming = message.isStreamingOverlay ||
                                    (message.status == ChatMessageStatus.STREAMING && uiState.isGenerating)
                                AssistantMessageBubble(
                                    message = message,
                                    isStreaming = isActivelyStreaming,
                                    canRetry = isLastMessage && uiState.canRetryLastTurn,
                                    onCopy = onCopyMessage,
                                    onRetry = onRetryLastTurn,
                                    onCitationClick = onCitationClick
                                )
                            }
                        }

                        if (uiState.isPreparing) {
                            item(key = "preparing_indicator") {
                                PreparingIndicatorRow()
                            }
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = showScrollToBottom,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(bottom = TejasSpacing.sm, end = TejasSpacing.xs)
                    ) {
                        ScrollToBottomButton(
                            onClick = {
                                scrollController.onScrollToBottomClicked()
                                coroutineScope.launch {
                                    if (uiState.messages.isNotEmpty()) {
                                        listState.animateScrollToItem(
                                            index = uiState.messages.lastIndex,
                                            scrollOffset = Int.MAX_VALUE
                                        )
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }

        val pendingMemory = uiState.pendingMemoryConfirmation
        if (pendingMemory != null) {
            MemoryConfirmationBanner(
                title = pendingMemory.candidate.title,
                content = pendingMemory.candidate.content,
                onConfirm = onConfirmMemory,
                onCancel = onCancelMemory,
                modifier = Modifier.padding(top = TejasSpacing.xs)
            )
        }

        AssistantMessageComposer(
            value = uiState.inputText,
            canSend = uiState.canSendMessage,
            generationState = uiState.generationState,
            voiceAllowed = uiState.resolvedConfig.voicePolicy.isVoiceInputAllowed,
            voiceModeLabel = uiState.resolvedConfig.voicePolicy.mode.label,
            placeholderText = composerPlaceholder,
            onValueChange = onInputChange,
            onSend = onSend,
            onCancel = onCancelGeneration,
            onMicClick = onMicClick,
            modifier = Modifier.padding(top = TejasSpacing.xs, bottom = TejasSpacing.sm)
        )
    }
}

@Composable
private fun MemoryConfirmationBanner(
    title: String,
    content: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(0.75.dp, colors.accentPrimary.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TejasSpacing.md, vertical = TejasSpacing.sm)
        ) {
            Text(
                text = "Should I save this memory?",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.size(4.dp))
            Text(
                text = "$title: $content",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.size(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onCancel) {
                    Text("Cancel")
                }
                Spacer(modifier = Modifier.width(TejasSpacing.xs))
                Button(onClick = onConfirm) {
                    Text("Save")
                }
            }
        }
    }
}

@Composable
private fun AssistantErrorBanner(
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = TejasSpacing.md, end = TejasSpacing.xs, top = TejasSpacing.xs, bottom = TejasSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(TejasSpacing.sm))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss error",
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

// --- Compose Previews (preview-only fixtures; never used in production) ---

private fun previewReadyModel() = AssistantModelAvailability.Ready(
    modelId = "qwen2_5_1_5b",
    displayName = "Qwen2.5 1.5B",
    contextLength = 2048
)

private fun previewMessages() = listOf(
    AssistantUiMessage(
        id = 1L,
        role = ChatMessageRole.USER,
        content = "Summarize how Room migrations preserve existing user data.",
        status = ChatMessageStatus.COMPLETED
    ),
    AssistantUiMessage(
        id = 2L,
        role = ChatMessageRole.ASSISTANT,
        content = "Room runs explicit additive SQL migrations in order from the user's current version to the target version.\n\nBy avoiding destructive fallbacks and creating only new tables and indexes, existing records, FTS virtual tables, and triggers remain completely intact.",
        status = ChatMessageStatus.COMPLETED,
        modelId = "qwen2_5_1_5b",
        generatedTokens = 44
    )
)

@Composable
private fun PreviewHost(
    themeMode: TejasThemeMode,
    state: AssistantUiState
) {
    TejasTheme(themeMode = themeMode) {
        Surface(color = MaterialTheme.colorScheme.background) {
            AssistantScreenContent(
                uiState = state,
                activeModelLabel = "Qwen2.5 1.5B",
                onInputChange = {},
                onSend = {},
                onSuggestionClick = {},
                onCancelGeneration = {},
                onRetryLastTurn = {},
                onNewConversation = {},
                onOpenHistory = {},
                onOpenModelManager = {},
                onMicClick = {},
                onCopyMessage = {},
                onDismissError = {}
            )
        }
    }
}

@Preview(name = "Empty - Dark", showBackground = true)
@Composable
private fun AssistantEmptyDarkPreview() {
    PreviewHost(
        themeMode = TejasThemeMode.DARK,
        state = AssistantUiState(
            status = AssistantScreenStatus.EMPTY,
            conversationId = 1L,
            conversationTitle = "TEJAS Assistant",
            modelAvailability = previewReadyModel()
        )
    )
}

@Preview(name = "Empty - Light", showBackground = true)
@Composable
private fun AssistantEmptyLightPreview() {
    PreviewHost(
        themeMode = TejasThemeMode.LIGHT,
        state = AssistantUiState(
            status = AssistantScreenStatus.EMPTY,
            conversationId = 1L,
            conversationTitle = "TEJAS Assistant",
            modelAvailability = previewReadyModel()
        )
    )
}

@Preview(name = "Conversation - Dark", showBackground = true)
@Composable
private fun AssistantConversationDarkPreview() {
    PreviewHost(
        themeMode = TejasThemeMode.DARK,
        state = AssistantUiState(
            status = AssistantScreenStatus.READY,
            conversationId = 1L,
            conversationTitle = "Room Migrations",
            messages = previewMessages(),
            modelAvailability = previewReadyModel()
        )
    )
}

@Preview(name = "Streaming - Dark", showBackground = true)
@Composable
private fun AssistantStreamingPreview() {
    PreviewHost(
        themeMode = TejasThemeMode.DARK,
        state = AssistantUiState(
            status = AssistantScreenStatus.READY,
            conversationId = 1L,
            conversationTitle = "Streaming Demo",
            messages = listOf(
                AssistantUiMessage(1L, ChatMessageRole.USER, "Explain coroutines briefly.", ChatMessageStatus.COMPLETED),
                AssistantUiMessage(2L, ChatMessageRole.ASSISTANT, "Coroutines let you write asynchronous code sequentially without blocking threads", ChatMessageStatus.STREAMING, isStreamingOverlay = true)
            ),
            generationState = GenerationState.Generating("r1", 1L, 1L, 2L, "Coroutines let you write asynchronous code sequentially without blocking threads", "qwen2_5_1_5b", "Qwen2.5 1.5B", 0L, 12),
            modelAvailability = previewReadyModel()
        )
    )
}

@Preview(name = "Cancelled & Error - Light", showBackground = true)
@Composable
private fun AssistantCancelledAndErrorPreview() {
    PreviewHost(
        themeMode = TejasThemeMode.LIGHT,
        state = AssistantUiState(
            status = AssistantScreenStatus.READY,
            conversationId = 1L,
            conversationTitle = "Error States",
            messages = listOf(
                AssistantUiMessage(1L, ChatMessageRole.USER, "Write a long guide.", ChatMessageStatus.COMPLETED),
                AssistantUiMessage(2L, ChatMessageRole.ASSISTANT, "Here is the first part before you stopped…", ChatMessageStatus.CANCELLED),
                AssistantUiMessage(3L, ChatMessageRole.USER, "Try again with huge input.", ChatMessageStatus.COMPLETED),
                AssistantUiMessage(4L, ChatMessageRole.ASSISTANT, "", ChatMessageStatus.ERROR, errorMessage = "Your message is too long for the active model's context window.")
            ),
            modelAvailability = previewReadyModel()
        )
    )
}

@Preview(name = "No Model - Dark", showBackground = true)
@Composable
private fun AssistantNoModelPreview() {
    PreviewHost(
        themeMode = TejasThemeMode.DARK,
        state = AssistantUiState(
            status = AssistantScreenStatus.EMPTY,
            conversationId = 1L,
            conversationTitle = "TEJAS Assistant",
            modelAvailability = AssistantModelAvailability.NoModelSelected
        )
    )
}

@Preview(name = "Model Loading - Light", showBackground = true)
@Composable
private fun AssistantModelLoadingPreview() {
    PreviewHost(
        themeMode = TejasThemeMode.LIGHT,
        state = AssistantUiState(
            status = AssistantScreenStatus.EMPTY,
            conversationId = 1L,
            conversationTitle = "TEJAS Assistant",
            modelAvailability = AssistantModelAvailability.Loading("Qwen2.5 1.5B")
        )
    )
}
