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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prem.tejas.ui.components.SpatialGlassCard
import com.prem.tejas.ui.components.TejasSectionHeader
import com.prem.tejas.ui.screens.home.HomeDashboardDestination
import com.prem.tejas.ui.screens.home.HomeTodaySummary
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TodayOverviewSection(
    summary: HomeTodaySummary,
    onDestinationClick: (HomeDashboardDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    val dateContext = remember(summary.date) {
        summary.date.format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault()))
    }

    Column(modifier = modifier.fillMaxWidth()) {
        TejasSectionHeader(title = "Today's Overview")
        Spacer(modifier = Modifier.height(TejasSpacing.xs))

        SpatialGlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = TejasShapeTokens.CardShape,
            contentPadding = PaddingValues(TejasSpacing.lg)
        ) {
            when {
                summary.isLoading -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = colors.accentPrimary
                        )
                        Text(
                            text = "Loading today's overview...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                    }
                }

                summary.errorMessage != null &&
                    summary.totalDailyItems == 0 &&
                    summary.calendar.totalTodayCount == 0 -> {
                    Text(
                        text = summary.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                else -> {
                    val headlineText = if (summary.totalDailyItems > 0) {
                        "${summary.completedDailyItems} of ${summary.totalDailyItems} daily items completed"
                    } else {
                        "No tasks or habits due today"
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = headlineText,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(TejasSpacing.xxs))
                            Text(
                                text = "$dateContext · Tasks & Habits",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                        Text(
                            text = "Live",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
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
                                .fillMaxWidth(summary.dailyCompletionFraction)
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
            }
        }

        Spacer(modifier = Modifier.height(TejasSpacing.md))

        // Row 1: Tasks & Reminders
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.md)
        ) {
            val tasks = summary.tasks
            val taskValue = if (tasks.dueTodayTotal > 0) {
                "${tasks.dueTodayCompleted}/${tasks.dueTodayTotal} due"
            } else {
                "0 due"
            }
            val taskDetail = when {
                tasks.dueTodayTotal > 0 ->
                    "${tasks.dueTodayRemaining} remaining · ${tasks.dueTodayCompleted} done"
                tasks.pendingBacklogCount > 0 ->
                    "${tasks.pendingBacklogCount} pending overall"
                else -> "No tasks due today"
            }
            TodayDetailTile(
                title = "Tasks",
                value = taskValue,
                detail = taskDetail,
                icon = Icons.Rounded.TaskAlt,
                accentColor = colors.accentPrimary,
                onClick = { onDestinationClick(HomeDashboardDestination.TASKS) },
                modifier = Modifier.weight(1f)
            )

            val reminders = summary.reminders
            val reminderValue = "${reminders.scheduledTodayTotal} today"
            val reminderDetail = when {
                reminders.scheduledTodayTotal > 0 ->
                    "${reminders.scheduledTodayPending} pending · ${reminders.scheduledTodayCompleted} done"
                reminders.totalPendingCount > 0 ->
                    "${reminders.totalPendingCount} pending alerts"
                else -> "None scheduled today"
            }
            TodayDetailTile(
                title = "Reminders",
                value = reminderValue,
                detail = reminderDetail,
                icon = Icons.Rounded.EventAvailable,
                accentColor = colors.accentSecondary,
                onClick = { onDestinationClick(HomeDashboardDestination.REMINDERS) },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(TejasSpacing.md))

        // Row 2: Habits & Goals
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.md)
        ) {
            val habits = summary.habits
            val habitValue = if (habits.scheduledTodayCount > 0) {
                "${habits.completedTodayCount}/${habits.scheduledTodayCount}"
            } else {
                "0 today"
            }
            val habitDetail = if (habits.scheduledTodayCount > 0) {
                "${habits.remainingTodayCount} remaining today"
            } else {
                "No active habits today"
            }
            TodayDetailTile(
                title = "Habits",
                value = habitValue,
                detail = habitDetail,
                icon = Icons.Rounded.Loop,
                accentColor = colors.accentPrimary,
                onClick = { onDestinationClick(HomeDashboardDestination.HABITS) },
                modifier = Modifier.weight(1f)
            )

            val goals = summary.goals
            val goalValue = if (goals.activeGoalsCount > 0) {
                "${goals.averageProgressPercent}% avg"
            } else if (goals.completedGoalsCount > 0) {
                "${goals.completedGoalsCount} done"
            } else {
                "0 active"
            }
            val goalDetail = when {
                goals.activeGoalsCount > 0 && !goals.featuredGoalTitle.isNullOrBlank() ->
                    "${goals.activeGoalsCount} active · ${goals.featuredGoalTitle}"
                goals.activeGoalsCount > 0 ->
                    "${goals.activeGoalsCount} active long-term"
                goals.completedGoalsCount > 0 ->
                    "All goals completed"
                else -> "No active goals"
            }
            TodayDetailTile(
                title = "Goals",
                value = goalValue,
                detail = goalDetail,
                icon = Icons.Rounded.Flag,
                accentColor = colors.accentSecondary,
                onClick = { onDestinationClick(HomeDashboardDestination.GOALS) },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(TejasSpacing.md))

        // Today's Calendar Agenda Preview
        SpatialGlassCard(
            onClick = { onDestinationClick(HomeDashboardDestination.CALENDAR) },
            modifier = Modifier.fillMaxWidth(),
            shape = TejasShapeTokens.CardShape,
            contentPadding = PaddingValues(TejasSpacing.lg)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarMonth,
                        contentDescription = null,
                        tint = colors.accentPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Today's Calendar",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = if (summary.calendar.totalTodayCount == 1) {
                        "1 event"
                    } else {
                        "${summary.calendar.totalTodayCount} events"
                    },
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.accentPrimary
                )
            }
            Spacer(modifier = Modifier.height(TejasSpacing.sm))
            if (summary.calendar.events.isEmpty()) {
                Text(
                    text = "No events scheduled for today · Tap to open Calendar",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            } else {
                summary.calendar.events.forEach { event ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = TejasSpacing.xxs),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = event.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(TejasSpacing.sm))
                        Text(
                            text = event.timeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                }
                if (summary.calendar.totalTodayCount > summary.calendar.events.size) {
                    Text(
                        text = "+${summary.calendar.totalTodayCount - summary.calendar.events.size} more today",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accentPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun TodayDetailTile(
    title: String,
    value: String,
    detail: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    SpatialGlassCard(
        onClick = onClick,
        modifier = modifier,
        shape = TejasShapeTokens.CardShape,
        contentPadding = PaddingValues(TejasSpacing.md)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(TejasSpacing.xs))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(TejasSpacing.xxs))
        Text(
            text = detail,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
