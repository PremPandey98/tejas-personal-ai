package com.prem.tejas.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme

@Composable
fun GlassQuickActionTile(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    usePurpleAccent: Boolean = false
) {
    val colors = TejasTheme.colors
    val iconTint = if (usePurpleAccent) colors.accentSecondary else colors.accentPrimary
    val badgeBrush = if (usePurpleAccent) {
        Brush.linearGradient(
            listOf(
                colors.accentSecondary.copy(alpha = 0.22f),
                colors.surfaceElevated.copy(alpha = 0.65f)
            )
        )
    } else {
        Brush.linearGradient(
            listOf(
                colors.accentPrimary.copy(alpha = 0.20f),
                colors.accentSecondary.copy(alpha = 0.22f)
            )
        )
    }

    SpatialGlassCard(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = 96.dp),
        shape = TejasShapeTokens.CardShape
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(TejasShapeTokens.ChipShape)
                .background(badgeBrush),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.height(TejasSpacing.md))
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

