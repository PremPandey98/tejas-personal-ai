package com.prem.tejas.ui.components

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.prem.tejas.ui.theme.TejasTheme
import kotlin.math.PI
import kotlin.math.sin

enum class WaveformSide {
    LEFT_CYAN,
    RIGHT_PURPLE
}

@Composable
fun TejasWaveform(
    side: WaveformSide,
    modifier: Modifier = Modifier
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
    val phase = if (reduceMotion) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "tejas_waveform_loop")
        val animatedPhase by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "waveform_phase"
        )
        animatedPhase
    }

    val primaryPath = remember { Path() }
    val secondaryPath = remember { Path() }

    val waveBrush = remember(side, colors) {
        when (side) {
            WaveformSide.LEFT_CYAN -> Brush.horizontalGradient(
                colors = listOf(
                    colors.brandCyan.copy(alpha = 0.15f),
                    colors.brandCyan.copy(alpha = 0.90f)
                )
            )
            WaveformSide.RIGHT_PURPLE -> Brush.horizontalGradient(
                colors = listOf(
                    colors.accentPrimaryVariant.copy(alpha = 0.90f),
                    colors.accentSecondary.copy(alpha = 0.15f)
                )
            )
        }
    }

    val subWaveBrush = remember(side, colors) {
        when (side) {
            WaveformSide.LEFT_CYAN -> Brush.horizontalGradient(
                colors = listOf(
                    colors.brandBlue.copy(alpha = 0.10f),
                    colors.brandCyan.copy(alpha = 0.45f)
                )
            )
            WaveformSide.RIGHT_PURPLE -> Brush.horizontalGradient(
                colors = listOf(
                    colors.accentSecondary.copy(alpha = 0.45f),
                    colors.accentPrimaryVariant.copy(alpha = 0.10f)
                )
            )
        }
    }

    Canvas(modifier = modifier.height(48.dp)) {
        val w = size.width
        val h = size.height
        val midY = h / 2f
        val maxAmp = h * 0.34f
        val steps = 28
        val direction = if (side == WaveformSide.LEFT_CYAN) 1f else -1f

        primaryPath.reset()
        secondaryPath.reset()

        for (i in 0..steps) {
            val t = i.toFloat() / steps.toFloat()
            val x = t * w
            // Taper amplitude smoothly toward the outer edge, stronger near the orb
            val envelope = if (side == WaveformSide.LEFT_CYAN) {
                sin(t * PI * 0.85).toFloat()
            } else {
                sin((1f - t) * PI * 0.85).toFloat()
            }
            val y1 = midY + sin(t * 2.5f * PI.toFloat() - phase * direction) * maxAmp * envelope
            val y2 = midY + sin(t * 3.2f * PI.toFloat() + phase * direction * 0.8f) * (maxAmp * 0.55f) * envelope

            if (i == 0) {
                primaryPath.moveTo(x, y1)
                secondaryPath.moveTo(x, y2)
            } else {
                primaryPath.lineTo(x, y1)
                secondaryPath.lineTo(x, y2)
            }
        }

        drawPath(
            path = secondaryPath,
            brush = subWaveBrush,
            style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
        )
        drawPath(
            path = primaryPath,
            brush = waveBrush,
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

