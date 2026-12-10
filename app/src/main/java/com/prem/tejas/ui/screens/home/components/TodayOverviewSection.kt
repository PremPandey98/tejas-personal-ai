package com.prem.tejas.ui.screens.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.prem.tejas.ui.components.GlassMetricCard
import com.prem.tejas.ui.components.SpatialGlassCard
import com.prem.tejas.ui.components.TejasSectionHeader
import com.prem.tejas.ui.screens.home.OverviewMetric
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TodayOverviewSection(
    metrics: List<OverviewMetric>,
    onMetricClick: (OverviewMetric) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    val dateContext = remember {
        LocalDate.now().format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault()))
    }
    val totalItems = remember(metrics) {
        metrics.sumOf { it.count.toIntOrNull() ?: 0 }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        TejasSectionHeader(title = "Today's Overview")
        Spacer(modifier = Modifier.height(TejasSpacing.xs))

        SpatialGlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = TejasShapeTokens.CardShape,
            contentPadding = PaddingValues(TejasSpacing.lg)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "$totalItems active items scheduled",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(TejasSpacing.xxs))
                    Text(
                        text = "$dateContext · Tasks & Reminders",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Text(
                    text = "Sample",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.accentPrimary
                )
            }
            Spacer(modifier = Modifier.height(TejasSpacing.md))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(colors.borderSubtle.copy(alpha = 0.6f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.62f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(3.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    colors.accentPrimary,
                                    colors.accentSecondary
                                )
                            )
                        )
                )
            }
        }

        Spacer(modifier = Modifier.height(TejasSpacing.md))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.md)
        ) {
            metrics.forEach { metric ->
                key(metric.id) {
                    val accent = if (metric.usePurpleAccent) colors.accentSecondary else colors.accentPrimary
                    GlassMetricCard(
                        value = metric.count,
                        label = metric.label,
                        icon = metric.icon,
                        accentColor = accent,
                        onClick = { onMetricClick(metric) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
