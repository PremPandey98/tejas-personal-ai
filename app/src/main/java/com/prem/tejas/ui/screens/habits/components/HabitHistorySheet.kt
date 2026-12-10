package com.prem.tejas.ui.screens.habits.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.prem.tejas.ui.components.TejasPrimaryButton
import com.prem.tejas.ui.components.TejasSecondaryButton
import com.prem.tejas.ui.screens.habits.HabitCardModel
import com.prem.tejas.ui.screens.habits.HabitDayStatus
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HabitHistorySheet(
    model: HabitCardModel,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onResetToday: () -> Unit,
    onDeleteRequest: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = TejasTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val dateFormatter = DateTimeFormatter.ofPattern("EEE, dd MMM", Locale.getDefault())

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = TejasSpacing.screenHorizontal)
                .padding(bottom = TejasSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(TejasSpacing.md)
        ) {
            Text(
                text = model.habit.title,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
            ) {
                StatPill(
                    label = "Current",
                    value = "${model.stats.currentStreak}d",
                    modifier = Modifier.weight(1f)
                )
                StatPill(
                    label = "Longest",
                    value = "${model.stats.longestStreak}d",
                    modifier = Modifier.weight(1f)
                )
                StatPill(
                    label = "Weekly",
                    value = "${model.stats.weeklyCompletionPercent}%",
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = "7-Day History",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )

            Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.xs)) {
                model.sevenDayHistory.reversed().forEach { day ->
                    val (statusLabel, statusColor) = when (day.status) {
                        HabitDayStatus.COMPLETED -> "Completed (${day.completedCount}/${day.targetCount})" to colors.brandCyan
                        HabitDayStatus.MISSED -> "Missed (${day.completedCount}/${day.targetCount})" to MaterialTheme.colorScheme.error
                        HabitDayStatus.PENDING_TODAY -> "Pending (${day.completedCount}/${day.targetCount})" to colors.electricPurple
                        HabitDayStatus.REST -> "Rest day" to colors.mutedLavender
                        HabitDayStatus.BEFORE_START -> "Not started" to colors.mutedLavender.copy(alpha = 0.6f)
                    }
                    Surface(
                        shape = TejasShapeTokens.ChipShape,
                        color = colors.surfaceContainerHigh,
                        border = BorderStroke(1.dp, colors.glassBorderPurple.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = TejasSpacing.md, vertical = TejasSpacing.sm),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(statusColor)
                                )
                                Text(
                                    text = day.date.format(dateFormatter),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = statusColor
                            )
                        }
                    }
                }
            }

            if (model.stats.todayCompletedCount > 0) {
                TextButton(
                    onClick = onResetToday,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Reset today's progress", color = colors.mutedLavender)
                }
            }

            Spacer(modifier = Modifier.height(TejasSpacing.xs))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
            ) {
                TejasSecondaryButton(
                    text = "Archive",
                    onClick = onArchive,
                    modifier = Modifier.weight(1f)
                )
                TejasPrimaryButton(
                    text = "Edit",
                    onClick = onEdit,
                    modifier = Modifier.weight(1f)
                )
            }

            TextButton(
                onClick = onDeleteRequest,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text("Delete Habit", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun StatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    Surface(
        modifier = modifier,
        shape = TejasShapeTokens.ChipShape,
        color = colors.surfaceContainerHigh,
        border = BorderStroke(1.dp, colors.glassBorderPurple.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(vertical = TejasSpacing.sm, horizontal = TejasSpacing.xs),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.brandCyan
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.mutedLavender
            )
        }
    }
}

