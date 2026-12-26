package com.prem.tejas.ui.screens.assistant.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.prem.tejas.domain.knowledge.KnowledgeCitation
import com.prem.tejas.domain.model.ChatMessageStatus
import com.prem.tejas.ui.screens.assistant.AssistantUiMessage
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme

@Composable
fun UserMessageBubble(
    message: AssistantUiMessage,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.End
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 312.dp),
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = 20.dp,
                bottomEnd = 6.dp
            ),
            color = MaterialTheme.colorScheme.secondaryContainer,
            border = BorderStroke(0.5.dp, colors.borderSubtle)
        ) {
            SelectionContainer {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.5.sp,
                        lineHeight = 20.5.sp,
                        letterSpacing = 0.1.sp
                    ),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = TejasSpacing.lg, vertical = TejasSpacing.md)
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            formatMessageTime(message.createdAtMillis)?.let { timeLabel ->
                Text(
                    text = timeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary.copy(alpha = 0.72f)
                )
            }
            IconButton(
                onClick = { onCopy(message.content) },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = "Copy message",
                    tint = colors.textSecondary.copy(alpha = 0.7f),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
fun AssistantMessageBubble(
    message: AssistantUiMessage,
    isStreaming: Boolean,
    canRetry: Boolean,
    onCopy: (String) -> Unit,
    onRetry: () -> Unit,
    onCitationClick: (KnowledgeCitation) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(end = TejasSpacing.lg),
        horizontalAlignment = Alignment.Start
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = TejasSpacing.xs)
        ) {
            TejasSplitTMark(size = 18.dp, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "TEJAS",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp
                ),
                color = colors.accentPrimary
            )
        }

        if (message.content.isNotEmpty()) {
            AssistantMarkdownText(
                markdown = message.content,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (isStreaming) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                StreamingCursor()
                if (message.content.isEmpty()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Thinking…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            }
        } else {
            if (message.citations.isNotEmpty()) {
                AssistantCitationRow(
                    citations = message.citations,
                    onCitationClick = onCitationClick
                )
            }
            AssistantMessageStatus(
                status = message.status,
                errorMessage = message.errorMessage,
                generatedTokens = message.generatedTokens,
                createdAtMillis = message.createdAtMillis
            )
            AssistantMessageActions(
                hasContent = message.content.isNotEmpty(),
                canRetry = canRetry,
                onCopy = { onCopy(message.content) },
                onRetry = onRetry
            )
        }
    }
}

@Composable
fun StreamingCursor(modifier: Modifier = Modifier) {
    val colors = TejasTheme.colors
    val transition = rememberInfiniteTransition(label = "streaming_cursor")
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 520),
            repeatMode = RepeatMode.Reverse
        ),
        label = "cursor_alpha"
    )
    Box(
        modifier = modifier
            .size(width = 8.dp, height = 16.dp)
            .alpha(alpha)
            .clip(RoundedCornerShape(3.dp))
            .background(colors.accentPrimary)
    )
}

@Composable
fun AssistantMessageStatus(
    status: ChatMessageStatus,
    errorMessage: String?,
    generatedTokens: Int?,
    createdAtMillis: Long = 0L,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    val statusText = when (status) {
        ChatMessageStatus.CANCELLED -> "Stopped"
        ChatMessageStatus.INTERRUPTED -> errorMessage ?: "Interrupted"
        ChatMessageStatus.ERROR -> errorMessage ?: "Unable to complete response."
        ChatMessageStatus.STREAMING -> "Generating…"
        ChatMessageStatus.COMPLETED -> generatedTokens?.let { "$it tokens" }
    }
    val timeText = formatMessageTime(createdAtMillis)
    val label = listOfNotNull(timeText, statusText).joinToString(" · ")
    if (label.isEmpty()) return

    val textColor = if (status == ChatMessageStatus.ERROR) {
        MaterialTheme.colorScheme.error
    } else {
        colors.textSecondary
    }

    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = textColor,
        modifier = modifier.padding(top = 6.dp)
    )
}

private fun formatMessageTime(timestampMillis: Long): String? {
    if (timestampMillis <= 0L) return null
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestampMillis))
}

@Composable
fun AssistantMessageActions(
    hasContent: Boolean,
    canRetry: Boolean,
    onCopy: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!hasContent && !canRetry) return
    val colors = TejasTheme.colors

    Row(
        modifier = modifier.padding(top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (hasContent) {
            IconButton(
                onClick = onCopy,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = "Copy response",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        if (canRetry) {
            IconButton(
                onClick = onRetry,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Retry response",
                    tint = colors.accentPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun PreparingIndicatorRow(modifier: Modifier = Modifier) {
    val colors = TejasTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = TejasSpacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(14.dp),
            strokeWidth = 2.dp,
            color = colors.accentPrimary
        )
        Spacer(modifier = Modifier.width(TejasSpacing.sm))
        Text(
            text = "Preparing response…",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
    }
}

@Composable
fun ScrollToBottomButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = colors.surfaceElevated,
        border = BorderStroke(1.dp, colors.borderSubtle),
        shadowElevation = 4.dp,
        modifier = modifier.defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(44.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Scroll to latest message",
                tint = colors.accentPrimary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

