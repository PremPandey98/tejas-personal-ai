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
import androidx.compose.material.icons.rounded.MicNone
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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
    modifier: Modifier = Modifier
) {
    var messages by remember { mutableStateOf(AssistantSampleData.initialMessages) }
    var inputText by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    fun sendPrompt(prompt: String) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) return
        val nextId = messages.size + 1
        val userMsg = AssistantMessage(
            id = "u_$nextId",
            text = trimmed,
            isUser = true,
            timestamp = "Now"
        )
        val demoReply = AssistantMessage(
            id = "a_$nextId",
            text = "[Demo Response] Received \"$trimmed\". Real local/cloud AI reasoning is not connected yet.",
            isUser = false,
            timestamp = "Now",
            isDemo = true
        )
        messages = messages + userMsg + demoReply
        inputText = ""
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = TejasSpacing.screenHorizontal)
    ) {
        AssistantHeader(
            onNewConversation = {
                messages = emptyList()
                onShowNotice("Started a new demo conversation")
            },
            modifier = Modifier.padding(vertical = TejasSpacing.md)
        )

        if (messages.isEmpty()) {
            AssistantEmptyState(
                onPromptClick = { sendPrompt(it) },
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
                    items = messages,
                    key = { it.id }
                ) { message ->
                    AssistantMessageBubble(message = message)
                }
            }
        }

        AssistantComposer(
            value = inputText,
            onValueChange = { inputText = it },
            onSend = { sendPrompt(inputText) },
            onAttachmentClick = { onShowNotice("Attachments — Coming soon") },
            onMicClick = { onShowNotice("Voice input — Coming soon") },
            modifier = Modifier.padding(top = TejasSpacing.sm, bottom = TejasSpacing.xs)
        )
    }
}

@Composable
private fun AssistantHeader(
    onNewConversation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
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
            Column {
                Text(
                    text = "TEJAS AI",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Demo workspace · No LLM connected",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.mutedLavender
                )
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

@Composable
private fun AssistantEmptyState(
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
                text = "Try a sample prompt below to preview the local demo chat.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.mutedLavender,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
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
                Row(verticalAlignment = Alignment.CenterVertically) {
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
                modifier = Modifier.defaultMinSize(
                    minWidth = TejasSpacing.minTouchTarget,
                    minHeight = TejasSpacing.minTouchTarget
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.MicNone,
                    contentDescription = "Voice input",
                    tint = colors.lavender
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
