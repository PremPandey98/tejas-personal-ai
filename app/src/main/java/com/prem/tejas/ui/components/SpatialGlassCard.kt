package com.prem.tejas.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme

@Composable
fun SpatialGlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    shape: Shape = TejasShapeTokens.SpatialGlassShape,
    contentPadding: PaddingValues = PaddingValues(TejasSpacing.cardPadding),
    accentGlowBorder: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = TejasTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && onClick != null && enabled) 0.985f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "spatial_glass_press_scale"
    )

    val backgroundBrush = Brush.verticalGradient(
        colors = listOf(
            colors.glassFillTop,
            colors.glassFillBottom
        )
    )

    val borderBrush = Brush.linearGradient(
        colors = if (accentGlowBorder) {
            listOf(
                colors.accentPrimary.copy(alpha = 0.50f),
                colors.accentSecondary.copy(alpha = 0.40f),
                colors.accentPrimaryVariant.copy(alpha = 0.28f)
            )
        } else {
            listOf(
                colors.glassBorderCyan.copy(alpha = 0.25f),
                colors.borderSubtle
            )
        }
    )

    val cardModifier = modifier.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = cardModifier,
            enabled = enabled,
            interactionSource = interactionSource,
            shape = shape,
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, borderBrush)
        ) {
            Box(
                modifier = Modifier
                    .background(brush = backgroundBrush)
                    .padding(contentPadding)
            ) {
                Column(content = content)
            }
        }
    } else {
        Surface(
            modifier = cardModifier,
            shape = shape,
            color = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, borderBrush)
        ) {
            Box(
                modifier = Modifier
                    .background(brush = backgroundBrush)
                    .padding(contentPadding)
            ) {
                Column(content = content)
            }
        }
    }
}

