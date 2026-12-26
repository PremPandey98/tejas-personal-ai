package com.prem.tejas.ui.screens.assistant.components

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowOutward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prem.tejas.ui.screens.assistant.AssistantModelAvailability
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme

private val DefaultAssistantSuggestions = listOf(
    "Explain a topic simply",
    "Help organize my day",
    "Summarize something I provide",
    "Help me write something"
)

@Composable
fun AssistantWelcomeContent(
    modelAvailability: AssistantModelAvailability,
    showSuggestedPrompts: Boolean,
    onSuggestionClick: (String) -> Unit,
    onOpenModelManager: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    val subtitle = when (modelAvailability) {
        is AssistantModelAvailability.Ready ->
            "Running privately on your device with ${modelAvailability.displayName}."
        is AssistantModelAvailability.Loading ->
            "Preparing your local AI model. You can read past messages anytime."
        is AssistantModelAvailability.NotLoaded ->
            "Load ${modelAvailability.displayName} in AI Models to start chatting."
        is AssistantModelAvailability.Unavailable ->
            modelAvailability.message
        AssistantModelAvailability.NoModelSelected ->
            "Install and load a local AI model in AI Models to start private offline chat."
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = TejasSpacing.sm, vertical = TejasSpacing.lg),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TejasSplitTMark(size = 56.dp, contentDescription = "TEJAS Logo")

        Spacer(modifier = Modifier.height(TejasSpacing.md))

        Text(
            text = "How can I help today?",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(TejasSpacing.xs))

        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = TejasSpacing.md)
        )

        if (modelAvailability !is AssistantModelAvailability.Ready &&
            modelAvailability !is AssistantModelAvailability.Loading
        ) {
            Spacer(modifier = Modifier.height(TejasSpacing.md))
            Surface(
                onClick = onOpenModelManager,
                shape = TejasShapeTokens.ButtonShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, colors.accentPrimary.copy(alpha = 0.35f)),
                modifier = Modifier.defaultMinSize(minHeight = TejasSpacing.minTouchTarget)
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = TejasSpacing.lg, vertical = TejasSpacing.sm),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Open AI Models",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        if (showSuggestedPrompts) {
            Spacer(modifier = Modifier.height(TejasSpacing.lg))
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
            ) {
                DefaultAssistantSuggestions.forEach { prompt ->
                    Surface(
                        onClick = { onSuggestionClick(prompt) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = TejasSpacing.minTouchTarget),
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surfaceContainer,
                        border = BorderStroke(1.dp, colors.borderSubtle)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = TejasSpacing.lg, vertical = TejasSpacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = prompt,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(TejasSpacing.sm))
                            Icon(
                                imageVector = Icons.Rounded.ArrowOutward,
                                contentDescription = null,
                                tint = colors.accentPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

