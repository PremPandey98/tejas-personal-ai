package com.prem.tejas.ui.screens.home.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.prem.tejas.ui.components.SpatialGlassCard
import com.prem.tejas.ui.components.TejasAiOrb
import com.prem.tejas.ui.components.TejasWaveform
import com.prem.tejas.ui.components.WaveformSide
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme

private val AssistantQuickSuggestions = listOf(
    "Plan my day",
    "Set a goal",
    "Focus mode"
)

@Composable
fun AssistantCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showSuggestions: Boolean = true,
    onSuggestionClick: (String) -> Unit = { onClick() }
) {
    val colors = TejasTheme.colors

    SpatialGlassCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        accentGlowBorder = true,
        contentPadding = PaddingValues(TejasSpacing.xl)
    ) {
        Surface(
            shape = TejasShapeTokens.ChipShape,
            color = colors.accentPrimary.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, colors.accentPrimary.copy(alpha = 0.25f))
        ) {
            Row(
                modifier = Modifier.padding(
                    horizontal = TejasSpacing.sm,
                    vertical = TejasSpacing.xs
                ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = colors.accentPrimary,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(TejasSpacing.xs))
                Text(
                    text = "TEJAS AI",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.accentPrimary
                )
            }
        }

        Spacer(modifier = Modifier.height(TejasSpacing.md))

        Text(
            text = "How can I help you today?",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )

        Spacer(modifier = Modifier.height(TejasSpacing.xs))

        Text(
            text = "Ask anything, organize your day, or explore your personal intelligence system.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary
        )

        Spacer(modifier = Modifier.height(TejasSpacing.lg))

        // Symmetrical Waveform + Central Glowing AI Orb
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            TejasWaveform(
                side = WaveformSide.LEFT_CYAN,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(TejasSpacing.sm))
            TejasAiOrb(size = 88.dp)
            Spacer(modifier = Modifier.width(TejasSpacing.sm))
            TejasWaveform(
                side = WaveformSide.RIGHT_PURPLE,
                modifier = Modifier.weight(1f)
            )
        }

        if (showSuggestions) {
            Spacer(modifier = Modifier.height(TejasSpacing.lg))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
            ) {
                AssistantQuickSuggestions.forEach { suggestion ->
                    Surface(
                        onClick = { onSuggestionClick(suggestion) },
                        modifier = Modifier.defaultMinSize(minHeight = 36.dp),
                        shape = CircleShape,
                        color = colors.surfaceElevated.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, colors.borderSubtle)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = TejasSpacing.md, vertical = TejasSpacing.xs)
                        ) {
                            Text(
                                text = suggestion,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(TejasSpacing.md))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = TejasShapeTokens.ButtonShape,
            color = androidx.compose.ui.graphics.Color.Transparent,
            border = BorderStroke(1.dp, colors.accentPrimary.copy(alpha = 0.28f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(TejasShapeTokens.ButtonShape)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                colors.accentPrimary.copy(alpha = 0.14f),
                                colors.accentSecondary.copy(alpha = 0.16f)
                            )
                        )
                    )
                    .padding(horizontal = TejasSpacing.lg, vertical = TejasSpacing.md)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Start a conversation",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "Start a conversation",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
