package com.prem.tejas.ui.screens.assistant

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MicNone
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prem.tejas.domain.model.ResolvedAssistantConfig
import com.prem.tejas.ui.components.SpatialGlassCard
import com.prem.tejas.ui.components.TejasAiOrb
import com.prem.tejas.ui.components.TejasWaveform
import com.prem.tejas.ui.components.WaveformSide
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme

@Composable
fun AssistantScreen(
    onShowNotice: (String) -> Unit = {},
    activeModelLabel: String? = null,
    onOpenModelManager: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: AssistantViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is AssistantUiEvent.ShowNotice -> onShowNotice(event.message)
            }
        }
    }

    LaunchedEffect(uiState.messages.size) {
        if (uiState.messages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.messages.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = TejasSpacing.screenHorizontal)
    ) {
        AssistantHeader(
            resolvedConfig = uiState.resolvedConfig,
            activeModelLabel = activeModelLabel,
            onOpenModelManager = onOpenModelManager,
            onNewConversation = viewModel::startNewConversation,
            modifier = Modifier.padding(vertical = TejasSpacing.md)
        )

        if (uiState.messages.isEmpty()) {
            AssistantEmptyState(
                showSuggestedPrompts = uiState.resolvedConfig.proactivityPolicy.allowUnsolicitedSuggestions,
                onPromptClick = viewModel::sendPrompt,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = TejasSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(TejasSpacing.md)
            ) {
                items(
                    items = uiState.messages,
                    key = { it.id }
                ) { message ->
                    AssistantMessageBubble(message = message)
                }
            }
        }

        AssistantComposer(
            value = uiState.inputText,
            voiceAllowed = uiState.resolvedConfig.voicePolicy.isVoiceInputAllowed,
            voiceModeLabel = uiState.resolvedConfig.voicePolicy.mode.label,
            onValueChange = viewModel::updateInputText,
            onSend = { viewModel.sendPrompt() },
            onAttachmentClick = { onShowNotice("Attachments — Coming soon") },
            onMicClick = viewModel::onVoiceInputRequested,
            modifier = Modifier.padding(top = TejasSpacing.sm, bottom = TejasSpacing.xs)
        )
    }
}

@Composable
private fun AssistantHeader(
    resolvedConfig: ResolvedAssistantConfig,
    activeModelLabel: String?,
    onOpenModelManager: () -> Unit,
    onNewConversation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    val configSummary = buildString {
        append(resolvedConfig.preferredLanguage.displayName)
        append(" · ")
        append(resolvedConfig.communicationStyle.label)
        append(" · ")
        append(resolvedConfig.responseLength.label)
        append(" · ")
        append(resolvedConfig.proactivityPolicy.level.label)
        if (!resolvedConfig.voicePolicy.isVoiceInputAllowed) {
            append(" · Text Only")
        }
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f).padding(end = TejasSpacing.sm)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(colors.brandCyan.copy(alpha = 0.25f), colors.electricPurple.copy(alpha = 0.35f))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = colors.brandCyan,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(TejasSpacing.md))
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(
                    text = "TEJAS AI",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = configSummary,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.mutedLavender
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
        ) {
            if (activeModelLabel != null) {
                Surface(
                    onClick = onOpenModelManager,
                    shape = CircleShape,
                    color = colors.darkPurple.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, colors.glassBorderCyan.copy(alpha = 0.45f)),
                    modifier = Modifier.defaultMinSize(minHeight = TejasSpacing.minTouchTarget)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Memory,
                            contentDescription = "Manage local AI models",
                            tint = colors.brandCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = activeModelLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.brandCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 128.dp)
                        )
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color = colors.darkPurple.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, colors.glassBorderPurple.copy(alpha = 0.5f))
            ) {
                IconButton(
                    onClick = onNewConversation,
                    modifier = Modifier.defaultMinSize(
                        minWidth = TejasSpacing.minTouchTarget,
                        minHeight = TejasSpacing.minTouchTarget
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddComment,
                        contentDescription = "New conversation",
                        tint = colors.brandCyan
                    )
                }
            }
        }
    }
}

@Composable
private fun AssistantEmptyState(
    showSuggestedPrompts: Boolean,
    onPromptClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SpatialGlassCard(
            modifier = Modifier.fillMaxWidth(),
            accentGlowBorder = true,
            contentPadding = PaddingValues(TejasSpacing.xl)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                TejasWaveform(side = WaveformSide.LEFT_CYAN, modifier = Modifier.weight(1f))
                Spacer(modifier = Modifier.width(TejasSpacing.sm))
                TejasAiOrb(size = 84.dp)
                Spacer(modifier = Modifier.width(TejasSpacing.sm))
                TejasWaveform(side = WaveformSide.RIGHT_PURPLE, modifier = Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(TejasSpacing.lg))
            Text(
                text = "Ask TEJAS anything",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(TejasSpacing.xs))
            Text(
                text = if (showSuggestedPrompts) {
                    "Try a sample prompt below to preview the local demo chat."
                } else {
                    "On-Demand mode is active — type a prompt below whenever you need TEJAS."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.mutedLavender,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            if (showSuggestedPrompts) {
                Spacer(modifier = Modifier.height(TejasSpacing.lg))
                Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)) {
                    AssistantSampleData.suggestedPrompts.forEach { prompt ->
                        Surface(
                            onClick = { onPromptClick(prompt) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = TejasSpacing.minTouchTarget),
                            shape = TejasShapeTokens.ButtonShape,
                            color = colors.purpleSurface.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, colors.glassBorderCyan.copy(alpha = 0.35f))
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = TejasSpacing.lg, vertical = TejasSpacing.md),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = prompt,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.brandCyan
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AssistantMessageBubble(
    message: AssistantMessage,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    val alignment = if (message.isUser) Alignment.CenterEnd else Alignment.CenterStart

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = alignment
    ) {
        if (message.isUser) {
            Surface(
                modifier = Modifier.widthIn(max = 300.dp),
                shape = RoundedCornerShape(
                    topStart = 18.dp,
                    topEnd = 18.dp,
                    bottomStart = 18.dp,
                    bottomEnd = 4.dp
                ),
                color = colors.purpleSurface.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, colors.electricPurple.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(TejasSpacing.md)) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(TejasSpacing.xs))
                    Text(
                        text = message.timestamp,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.mutedLavender,
                        modifier = Modifier.align(Alignment.End)
                    )
                }
            }
        } else {
            SpatialGlassCard(
                modifier = Modifier.widthIn(max = 320.dp),
                accentGlowBorder = true,
                contentPadding = PaddingValues(TejasSpacing.md)
            ) {
                Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f).padding(end = TejasSpacing.sm)
        ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = colors.brandCyan,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(TejasSpacing.xs))
                    Text(
                        text = if (message.isDemo) "TEJAS AI · Demo" else "TEJAS AI",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.brandCyan
                    )
                }
                Spacer(modifier = Modifier.height(TejasSpacing.xs))
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(TejasSpacing.xs))
                Text(
                    text = message.timestamp,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.mutedLavender
                )
            }
        }
    }
}

@Composable
private fun AssistantComposer(
    value: String,
    voiceAllowed: Boolean,
    voiceModeLabel: String,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
    onAttachmentClick: () -> Unit,
    onMicClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors

    SpatialGlassCard(
        modifier = modifier.fillMaxWidth(),
        shape = TejasShapeTokens.FloatingNavShape,
        contentPadding = PaddingValues(horizontal = TejasSpacing.xs, vertical = TejasSpacing.xs)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onAttachmentClick,
                modifier = Modifier.defaultMinSize(
                    minWidth = TejasSpacing.minTouchTarget,
                    minHeight = TejasSpacing.minTouchTarget
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.AttachFile,
                    contentDescription = "Attach file",
                    tint = colors.mutedLavender
                )
            }

            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.weight(1f),
                placeholder = {
                    Text(
                        text = "Ask TEJAS...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.mutedLavender
                    )
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    cursorColor = colors.brandCyan,
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                )
            )

            IconButton(
                onClick = onMicClick,
                modifier = Modifier
                    .defaultMinSize(
                        minWidth = TejasSpacing.minTouchTarget,
                        minHeight = TejasSpacing.minTouchTarget
                    )
                    .alpha(if (voiceAllowed) 1f else 0.45f)
            ) {
                Icon(
                    imageVector = if (voiceAllowed) Icons.Rounded.MicNone else Icons.Rounded.MicOff,
                    contentDescription = if (voiceAllowed) {
                        "Voice input ($voiceModeLabel)"
                    } else {
                        "Voice input disabled in Text Only mode"
                    },
                    tint = if (voiceAllowed) colors.lavender else colors.mutedLavender
                )
            }

            Surface(
                onClick = onSend,
                enabled = value.isNotBlank(),
                shape = CircleShape,
                color = if (value.isNotBlank()) colors.brandCyan else colors.purpleSurface.copy(alpha = 0.6f),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Send message",
                        tint = if (value.isNotBlank()) MaterialTheme.colorScheme.onPrimary else colors.mutedLavender,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(TejasSpacing.xs))
        }
    }
}
