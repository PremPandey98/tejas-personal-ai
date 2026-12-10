package com.prem.tejas.ui.components

import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.prem.tejas.ui.theme.TejasTheme

@Composable
fun TejasAiOrb(
    modifier: Modifier = Modifier,
    size: Dp = 92.dp
) {
    val colors = TejasTheme.colors
    val context = LocalContext.current
    val reduceMotion = remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        } catch (_: Exception) {
            false
        }
    }
    val pulse = if (reduceMotion) {
        0.5f
    } else {
        val transition = rememberInfiniteTransition(label = "tejas_ai_orb_breathing")
        val animatedPulse by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "orb_pulse"
        )
        animatedPulse
    }

    val brandCyan = colors.accentPrimary
    val electricPurple = colors.accentSecondary
    val lavender = colors.accentPrimaryVariant
    val brandBlue = colors.brandBlue

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = this.size.minDimension / 2f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)

            // Outer ambient breathing halo (cyan + purple)
            val haloRadius = radius * (0.92f + 0.08f * pulse)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        electricPurple.copy(alpha = 0.42f + 0.14f * pulse),
                        brandCyan.copy(alpha = 0.22f + 0.10f * pulse),
                        Color.Transparent
                    ),
                    center = center,
                    radius = haloRadius
                ),
                radius = haloRadius,
                center = center
            )

            // Mid translucent glass sphere
            val midRadius = radius * 0.66f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        brandCyan.copy(alpha = 0.65f),
                        brandBlue.copy(alpha = 0.55f),
                        electricPurple.copy(alpha = 0.72f)
                    ),
                    center = Offset(center.x - midRadius * 0.22f, center.y - midRadius * 0.22f),
                    radius = midRadius * 1.2f
                ),
                radius = midRadius,
                center = center
            )

            // Crisp luminous rim
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(
                        brandCyan.copy(alpha = 0.85f),
                        lavender.copy(alpha = 0.70f)
                    )
                ),
                radius = midRadius,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Inner bright core
            val coreRadius = radius * (0.40f + 0.03f * pulse)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.28f),
                        brandCyan.copy(alpha = 0.24f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = coreRadius
                ),
                radius = coreRadius,
                center = center
            )
        }

        Icon(
            imageVector = Icons.Rounded.Mic,
            contentDescription = "TEJAS AI Voice",
            tint = Color.White,
            modifier = Modifier.size(26.dp)
        )
    }
}

