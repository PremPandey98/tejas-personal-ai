package com.prem.tejas.ui.screens.habits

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prem.tejas.domain.model.Habit
import com.prem.tejas.domain.model.HabitCategory
import com.prem.tejas.domain.model.HabitSchedule
import com.prem.tejas.domain.model.HabitScheduleType
import com.prem.tejas.ui.components.SpatialGlassCard
import com.prem.tejas.ui.components.TejasPrimaryButton
import com.prem.tejas.ui.screens.habits.components.HabitEditorSheet
import com.prem.tejas.ui.screens.habits.components.HabitHistorySheet
import com.prem.tejas.ui.screens.habits.components.displayName
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun HabitsScreen(
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: HabitViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is HabitUiEvent.ShowMessage -> onShowMessage(event.message)
            }
        }
    }

    LaunchedEffect(uiState.errorMessage) {
        val error = uiState.errorMessage
        if (error != null) {
            onShowMessage(error)
            viewModel.clearError()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = TejasSpacing.screenHorizontal)
    ) {
        HabitsHeader(
            onBack = onBack,
            onAddHabit = viewModel::onOpenCreateHabit,
            modifier = Modifier.padding(top = TejasSpacing.md, bottom = TejasSpacing.sm)
        )

        if (uiState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = TejasTheme.colors.brandCyan)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(bottom = TejasSpacing.xxl),
                verticalArrangement = Arrangement.spacedBy(TejasSpacing.md)
            ) {
                item(key = "dashboard") {
                    Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)) {
                        HabitsDashboardCard(uiState = uiState)
                        HabitFilterRow(
                            selectedFilter = uiState.selectedFilter,
                            onFilterSelected = viewModel::onFilterSelected
                        )
                        HabitCategoryFilterRow(
                            selectedCategory = uiState.selectedCategory,
                            onCategorySelected = viewModel::onCategorySelected
                        )
                    }
                }

                if (uiState.selectedFilter == HabitFilter.ARCHIVED) {
                    if (uiState.archivedHabits.isEmpty()) {
                        item(key = "empty_archived") {
                            HabitsEmptyCard(
                                title = "No archived habits",
                                subtitle = "Archived habits will appear here when you pause or store them.",
                                showAddButton = false,
                                onAddHabit = {}
                            )
                        }
                    } else {
                        items(
                            items = uiState.archivedHabits,
                            key = { "archived_${it.id}" }
                        ) { habit ->
                            ArchivedHabitCard(
                                habit = habit,
                                onRestore = { viewModel.onUnarchiveHabit(habit) },
                                onDelete = { viewModel.onRequestDeleteHabit(habit) }
                            )
                        }
                    }
                } else if (uiState.visibleHabits.isEmpty()) {
                    item(key = "empty_active") {
                        HabitsEmptyCard(
                            title = if (uiState.activeHabits.isEmpty()) {
                                "No habits yet"
                            } else {
                                "No matching habits"
                            },
                            subtitle = if (uiState.activeHabits.isEmpty()) {
                                "Build daily or weekly routines with streak tracking."
                            } else {
                                "Try switching filters or clearing the category selection."
                            },
                            showAddButton = uiState.activeHabits.isEmpty(),
                            onAddHabit = viewModel::onOpenCreateHabit
                        )
                    }
                } else {
                    items(
                        items = uiState.visibleHabits,
                        key = { it.habit.id }
                    ) { model ->
                        HabitCard(
                            model = model,
                            onIncrement = { viewModel.onIncrementTodayCompletion(model) },
                            onClick = { viewModel.onOpenHistory(model.habit.id) }
                        )
                    }
                }
            }
        }
    }

    val editorState = uiState.editorState
    if (editorState != null) {
        val editingHabit = uiState.activeHabits
            .firstOrNull { it.habit.id == editorState.editingHabitId }
            ?.habit
        HabitEditorSheet(
            editorState = editorState,
            onTitleChanged = viewModel::onEditorTitleChanged,
            onDescriptionChanged = viewModel::onEditorDescriptionChanged,
            onCategoryChanged = viewModel::onEditorCategoryChanged,
            onScheduleTypeChanged = viewModel::onEditorScheduleTypeChanged,
            onWeekdayToggled = viewModel::onEditorWeekdayToggled,
            onDailyTargetChanged = viewModel::onEditorDailyTargetChanged,
            onSave = viewModel::onSaveHabit,
            onDismiss = viewModel::onDismissEditor,
            onDeleteRequest = editingHabit?.let { habit ->
                { viewModel.onRequestDeleteHabit(habit) }
            }
        )
    }

    val historyModel = uiState.historyHabit
    if (historyModel != null) {
        HabitHistorySheet(
            model = historyModel,
            onEdit = {
                viewModel.onDismissHistory()
                viewModel.onOpenEditHabit(historyModel.habit)
            },
            onArchive = { viewModel.onArchiveHabit(historyModel.habit) },
            onResetToday = { viewModel.onResetTodayCompletion(historyModel) },
            onDeleteRequest = { viewModel.onRequestDeleteHabit(historyModel.habit) },
            onDismiss = viewModel::onDismissHistory
        )
    }

    val pendingDelete = uiState.habitPendingDeletion
    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = viewModel::onDismissDeleteDialog,
            title = { Text("Delete habit?") },
            text = {
                Text("Remove \"${pendingDelete.title}\" and all of its completion history?")
            },
            confirmButton = {
                TextButton(onClick = viewModel::onConfirmDeleteHabit) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::onDismissDeleteDialog) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun HabitsHeader(
    onBack: () -> Unit,
    onAddHabit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
        ) {
            Surface(
                shape = CircleShape,
                color = colors.darkPurple.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, colors.glassBorderPurple.copy(alpha = 0.5f))
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.defaultMinSize(
                        minWidth = TejasSpacing.minTouchTarget,
                        minHeight = TejasSpacing.minTouchTarget
                    )
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            Text(
                text = "Habits",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        Surface(
            shape = CircleShape,
            color = colors.brandCyan.copy(alpha = 0.18f),
            border = BorderStroke(1.dp, colors.brandCyan.copy(alpha = 0.5f))
        ) {
            IconButton(
                onClick = onAddHabit,
                modifier = Modifier.defaultMinSize(
                    minWidth = TejasSpacing.minTouchTarget,
                    minHeight = TejasSpacing.minTouchTarget
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Add Habit",
                    tint = colors.brandCyan
                )
            }
        }
    }
}

@Composable
private fun HabitsDashboardCard(uiState: HabitUiState) {
    val colors = TejasTheme.colors
    SpatialGlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(TejasSpacing.md)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Today's Progress",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.mutedLavender
                )
                Text(
                    text = "${uiState.completedTodayCount} / ${uiState.scheduledTodayCount} scheduled",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${uiState.averageWeeklyPercent}%",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = colors.brandCyan
                )
                Text(
                    text = "Weekly avg",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.mutedLavender
                )
            }
        }

        Spacer(modifier = Modifier.height(TejasSpacing.sm))

        LinearProgressIndicator(
            progress = { uiState.dailyProgressFraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape),
            color = colors.brandCyan,
            trackColor = colors.surfaceContainerHigh
        )

        Spacer(modifier = Modifier.height(TejasSpacing.sm))

        Text(
            text = "Best active streak: ${uiState.bestCurrentStreak} days",
            style = MaterialTheme.typography.bodySmall,
            color = colors.mutedLavender
        )
    }
}

@Composable
private fun HabitFilterRow(
    selectedFilter: HabitFilter,
    onFilterSelected: (HabitFilter) -> Unit
) {
    val colors = TejasTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
    ) {
        HabitFilter.entries.forEach { filter ->
            val selected = filter == selectedFilter
            Surface(
                onClick = { onFilterSelected(filter) },
                modifier = Modifier.defaultMinSize(minHeight = 36.dp),
                shape = CircleShape,
                color = if (selected) colors.brandCyan.copy(alpha = 0.2f) else colors.surfaceContainer,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (selected) colors.brandCyan else colors.glassBorderPurple.copy(alpha = 0.35f)
                )
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = TejasSpacing.md, vertical = TejasSpacing.xs)
                ) {
                    Text(
                        text = filter.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) colors.brandCyan else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun HabitCategoryFilterRow(
    selectedCategory: HabitCategory?,
    onCategorySelected: (HabitCategory?) -> Unit
) {
    val colors = TejasTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
    ) {
        HabitCategory.entries.forEach { category ->
            val selected = category == selectedCategory
            Surface(
                onClick = { onCategorySelected(category) },
                modifier = Modifier.defaultMinSize(minHeight = 32.dp),
                shape = TejasShapeTokens.ChipShape,
                color = if (selected) {
                    colors.electricPurple.copy(alpha = 0.22f)
                } else {
                    colors.surfaceContainer.copy(alpha = 0.65f)
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = if (selected) {
                        colors.electricPurple
                    } else {
                        colors.glassBorderPurple.copy(alpha = 0.25f)
                    }
                )
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = category.displayName(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) colors.lavender else colors.mutedLavender
                    )
                }
            }
        }
    }
}

@Composable
private fun HabitCard(
    model: HabitCardModel,
    onIncrement: () -> Unit,
    onClick: () -> Unit
) {
    val colors = TejasTheme.colors
    val habit = model.habit
    val stats = model.stats
    val isDone = stats.isScheduledToday && stats.isCompletedToday

    SpatialGlassCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        accentGlowBorder = isDone,
        contentPadding = PaddingValues(TejasSpacing.md)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = habit.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${habit.category.displayName()} • ${formatScheduleLabel(habit.schedule)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.mutedLavender
                )
            }

            Spacer(modifier = Modifier.width(TejasSpacing.sm))

            // Completion action button
            if (stats.isScheduledToday) {
                Surface(
                    onClick = onIncrement,
                    enabled = !isDone,
                    shape = CircleShape,
                    color = if (isDone) {
                        colors.brandCyan.copy(alpha = 0.24f)
                    } else {
                        colors.surfaceContainerHigh
                    },
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isDone) colors.brandCyan else colors.glassBorderPurple
                    ),
                    modifier = Modifier.defaultMinSize(minWidth = 64.dp, minHeight = 40.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (isDone) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Completed",
                                tint = colors.brandCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${stats.todayCompletedCount}/${stats.todayTargetCount}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = colors.brandCyan
                            )
                        } else {
                            Text(
                                text = if (stats.todayTargetCount == 1) {
                                    "Done"
                                } else {
                                    "${stats.todayCompletedCount}/${stats.todayTargetCount} +1"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            } else {
                Surface(
                    shape = CircleShape,
                    color = colors.surfaceContainerHigh
                ) {
                    Text(
                        text = "Rest day",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.mutedLavender,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(TejasSpacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocalFireDepartment,
                    contentDescription = null,
                    tint = if (stats.currentStreak > 0) colors.brandCyan else colors.mutedLavender,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "${stats.currentStreak}d streak • Best ${stats.longestStreak}d",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (stats.currentStreak > 0) colors.brandCyan else colors.mutedLavender
                )
            }

            // 7-day history dots
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                model.sevenDayHistory.forEach { day ->
                    val dotColor = when (day.status) {
                        HabitDayStatus.COMPLETED -> colors.brandCyan
                        HabitDayStatus.MISSED -> MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
                        HabitDayStatus.PENDING_TODAY -> colors.electricPurple
                        HabitDayStatus.REST, HabitDayStatus.BEFORE_START ->
                            colors.mutedLavender.copy(alpha = 0.25f)
                    }
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                }
            }
        }
    }
}

@Composable
private fun ArchivedHabitCard(
    habit: Habit,
    onRestore: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = TejasTheme.colors
    SpatialGlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(TejasSpacing.md)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = habit.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${habit.category.displayName()} • ${formatScheduleLabel(habit.schedule)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.mutedLavender
                )
            }
            Row {
                IconButton(onClick = onRestore) {
                    Icon(
                        imageVector = Icons.Rounded.Restore,
                        contentDescription = "Restore habit",
                        tint = colors.brandCyan
                    )
                }
                TextButton(onClick = onDelete) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun HabitsEmptyCard(
    title: String,
    subtitle: String,
    showAddButton: Boolean,
    onAddHabit: () -> Unit
) {
    val colors = TejasTheme.colors
    SpatialGlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(TejasSpacing.lg)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
        ) {
            Icon(
                imageVector = Icons.Rounded.Repeat,
                contentDescription = null,
                tint = colors.brandCyan,
                modifier = Modifier.size(32.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.mutedLavender,
                textAlign = TextAlign.Center
            )
            if (showAddButton) {
                TejasPrimaryButton(
                    text = "Add Habit",
                    onClick = onAddHabit
                )
            }
        }
    }
}

private fun formatScheduleLabel(schedule: HabitSchedule): String = when (schedule.scheduleType) {
    HabitScheduleType.DAILY -> if (schedule.dailyTarget > 1) "Daily (${schedule.dailyTarget}x)" else "Daily"
    HabitScheduleType.WEEKLY -> {
        val days = DayOfWeek.entries
            .filter { (schedule.weekdayMask and HabitSchedule.bitFor(it)) != 0 }
            .joinToString(", ") { it.getDisplayName(TextStyle.SHORT, Locale.getDefault()) }
        if (schedule.dailyTarget > 1) "$days (${schedule.dailyTarget}x)" else days
    }
}

