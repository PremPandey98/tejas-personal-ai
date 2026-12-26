package com.prem.tejas.ui.screens.assistant.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.prem.tejas.R
import com.prem.tejas.ui.screens.assistant.AssistantModelAvailability
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme

/**
 * Canonical approved TEJAS cyan/blue split-T logo asset (`R.drawable.tejas_logo`), matching
 * HomeHeader and SettingsScreen while preserving original proportions and color treatment.
 */
@Composable
fun TejasSplitTMark(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    contentDescription: String? = "TEJAS Logo"
) {
    Image(
        painter = painterResource(id = R.drawable.tejas_logo),
        contentDescription = contentDescription,
        contentScale = ContentScale.Fit,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape((size.value * 0.22f).dp))
    )
}

@Composable
fun AssistantChatHeader(
    title: String,
    modelAvailability: AssistantModelAvailability,
    fallbackModelLabel: String?,
    onOpenHistory: () -> Unit,
    onOpenModelManager: () -> Unit,
    onNewConversation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = TejasSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .padding(end = TejasSpacing.sm)
        ) {
            TejasSplitTMark(size = 34.dp, contentDescription = "TEJAS Logo")
            Spacer(modifier = Modifier.width(TejasSpacing.sm))
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(
                    text = title.ifBlank { "TEJAS Assistant" },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                AssistantModelStatusChip(
                    modelAvailability = modelAvailability,
                    fallbackModelLabel = fallbackModelLabel,
                    onClick = onOpenModelManager
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
        ) {
            Surface(
                shape = CircleShape,
                color = colors.surfaceContainer,
                border = BorderStroke(1.dp, colors.borderSubtle)
            ) {
                IconButton(
                    onClick = onOpenHistory,
                    modifier = Modifier.defaultMinSize(
                        minWidth = TejasSpacing.minTouchTarget,
                        minHeight = TejasSpacing.minTouchTarget
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = "Conversation history",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = colors.surfaceContainer,
                border = BorderStroke(1.dp, colors.borderSubtle)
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
                        tint = colors.accentPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun AssistantModelStatusChip(
    modelAvailability: AssistantModelAvailability,
    fallbackModelLabel: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors

    val (dotColor, label) = when (modelAvailability) {
        is AssistantModelAvailability.Ready -> {
            colors.success to "${modelAvailability.displayName} · Ready"
        }
        is AssistantModelAvailability.Loading -> {
            val loadingText = modelAvailability.displayName
                ?.let { "Loading $it…" }
                ?: "Loading model…"
            colors.warning to loadingText
        }
        is AssistantModelAvailability.NotLoaded -> {
            colors.textSecondary to "${modelAvailability.displayName} · Off"
        }
        is AssistantModelAvailability.Unavailable -> {
            MaterialTheme.colorScheme.error to "Model unavailable"
        }
        AssistantModelAvailability.NoModelSelected -> {
            val text = fallbackModelLabel?.takeIf { it.isNotBlank() && it != "Models" }
                ?: "No model selected"
            colors.textSecondary to text
        }
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = colors.surfaceContainer.copy(alpha = 0.7f),
        border = BorderStroke(0.5.dp, colors.borderSubtle.copy(alpha = 0.8f)),
        modifier = modifier
            .padding(top = 2.dp)
            .semantics { contentDescription = "Model status: $label. Tap to open AI Models." }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 190.dp)
            )
        }
    }
}

