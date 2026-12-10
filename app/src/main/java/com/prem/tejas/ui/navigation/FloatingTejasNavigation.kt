package com.prem.tejas.ui.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme

@Composable
fun FloatingTejasNavigation(
    currentDestination: TejasDestination,
    onDestinationSelected: (TejasDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(
                horizontal = TejasSpacing.screenHorizontal,
                vertical = TejasSpacing.md
            )
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = TejasShapeTokens.FloatingNavShape,
            color = Color.Transparent,
            shadowElevation = 12.dp,
            border = BorderStroke(
                width = 1.dp,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        colors.electricPurple.copy(alpha = 0.45f),
                        colors.brandCyan.copy(alpha = 0.30f),
                        colors.electricPurple.copy(alpha = 0.45f)
                    )
                )
            )
        ) {
            Row(
                modifier = Modifier
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                colors.navFillTop,
                                colors.navFillBottom
                            )
                        )
                    )
                    .padding(horizontal = TejasSpacing.sm, vertical = TejasSpacing.xs),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TejasDestination.entries.forEach { destination ->
                    val selected = destination == currentDestination
                    FloatingNavItem(
                        destination = destination,
                        selected = selected,
                        onClick = { onDestinationSelected(destination) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingNavItem(
    destination: TejasDestination,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    val selectedColor = MaterialTheme.colorScheme.primary
    val unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
    val iconColor by animateColorAsState(
        targetValue = if (selected) selectedColor else unselectedColor,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "nav_icon_color"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) selectedColor else unselectedColor,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "nav_text_color"
    )
    val pillBackground = if (selected) {
        Brush.horizontalGradient(
            colors = listOf(
                colors.navSelectedPillStart,
                colors.navSelectedPillEnd
            )
        )
    } else {
        Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
    }

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = TejasSpacing.minTouchTarget)
            .clip(RoundedCornerShape(16.dp))
            .background(pillBackground)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(vertical = TejasSpacing.xs, horizontal = TejasSpacing.xxs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
            contentDescription = destination.label,
            tint = iconColor,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = destination.label,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

