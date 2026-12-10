package com.prem.tejas.ui.screens.goals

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
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Flag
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
import com.prem.tejas.domain.model.GoalCategory
import com.prem.tejas.domain.model.GoalProgressMode
import com.prem.tejas.domain.model.GoalStatus
import com.prem.tejas.ui.components.SpatialGlassCard
import com.prem.tejas.ui.components.TejasPrimaryButton
import com.prem.tejas.ui.screens.goals.components.GoalDetailSheet
import com.prem.tejas.ui.screens.goals.components.GoalEditorSheet
import com.prem.tejas.ui.screens.goals.components.MilestoneEditorDialog
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun GoalsScreen(
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: GoalViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = TejasTheme.colors

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is GoalUiEvent.ShowMessage -> onShowMessage(event.message)
            }
        }
    }

    LaunchedEffect(uiState.errorMessage) {
        val error = uiState.errorMessage
        if (error != null) {
            onShowMessage(error)
            viewModel.dismissError()
        }
    }

    Column(
        modifier = modifier.fillMaxSize()
    ) {
        GoalsTopBar(
            onBack = onBack,
            onCreateClick = viewModel::openCreateGoal
        )

        if (uiState.isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = colors.accentPrimary)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = TejasSpacing.screenHorizontal,
                    end = TejasSpacing.screenHorizontal,
                    top = TejasSpacing.sm,
                    bottom = TejasSpacing.xxl
                ),
                verticalArrangement = Arrangement.spacedBy(TejasSpacing.md)
            ) {
                item(key = "goals_overview") {
                    GoalsOverviewCard(uiState = uiState)
                }

                item(key = "goals_filters") {
                    Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)) {
                        GoalFilterRow(
                            selectedFilter = uiState.selectedFilter,
                            onFilterSelected = viewModel::onFilterSelected
                        )
                        GoalCategoryFilterRow(
                            selectedCategory = uiState.selectedCategory,
                            onCategorySelected = viewModel::onCategorySelected
                        )
                    }
                }

                if (uiState.visibleGoals.isEmpty()) {
                    item(key = "goals_empty") {
                        val isUnfilteredEmpty = uiState.allGoals.isEmpty()
                        GoalsEmptyStateCard(
                            title = if (isUnfilteredEmpty) "No goals yet" else "No matching goals",
                            subtitle = if (isUnfilteredEmpty) {
                                "Set measurable goals and break them down into milestones."
                            } else {
                                "Try switching filters or clearing the category selection."
                            },
                            showCreateButton = isUnfilteredEmpty,
                            onCreateClick = viewModel::openCreateGoal
                        )
                    }
                } else {
                    items(
                        items = uiState.visibleGoals,
                        key = { "goal_${it.goal.id}" }
                    ) { model ->
                        GoalCard(
                            model = model,
                            onClick = { viewModel.openGoalDetails(model.goal.id) },
                            onToggleComplete = {
                                if (model.goal.status == GoalStatus.COMPLETED) {
                                    viewModel.onReopenGoal(model.goal)
                                } else {
                                    viewModel.onMarkGoalCompleted(model.goal)
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    val selectedGoal = uiState.selectedGoal
    if (selectedGoal != null) {
        GoalDetailSheet(
            model = selectedGoal,
            onDismiss = viewModel::dismissGoalDetails,
            onEditGoal = {
                viewModel.dismissGoalDetails()
                viewModel.openEditGoal(selectedGoal.goal)
            },
            onDeleteGoal = { viewModel.requestDeleteGoal(selectedGoal.goal) },
            onMarkCompleted = { viewModel.onMarkGoalCompleted(selectedGoal.goal) },
            onReopenGoal = { viewModel.onReopenGoal(selectedGoal.goal) },
            onTogglePause = { viewModel.onTogglePauseGoal(selectedGoal.goal) },
            onManualProgressStep = { delta ->
                viewModel.onManualProgressStep(selectedGoal.goal, delta)
            },
            onAddMilestone = { viewModel.openAddMilestone(selectedGoal.goal.id) },
            onToggleMilestone = viewModel::onToggleMilestoneCompleted,
            onEditMilestone = viewModel::openEditMilestone,
            onDeleteMilestone = viewModel::requestDeleteMilestone
        )
    }

    val editorState = uiState.editorState
    if (editorState != null) {
        GoalEditorSheet(
            state = editorState,
            onTitleChanged = viewModel::onGoalTitleChanged,
            onDescriptionChanged = viewModel::onGoalDescriptionChanged,
            onCategoryChanged = viewModel::onGoalCategoryChanged,
            onProgressModeChanged = viewModel::onGoalProgressModeChanged,
            onManualProgressChanged = viewModel::onGoalManualProgressChanged,
            onStartEpochDayChanged = viewModel::onGoalStartEpochDayChanged,
            onTargetEpochDayChanged = viewModel::onGoalTargetEpochDayChanged,
            onDismiss = viewModel::dismissGoalEditor,
            onSave = viewModel::saveGoal
        )
    }

    val milestoneEditor = uiState.milestoneEditorState
    if (milestoneEditor != null) {
        MilestoneEditorDialog(
            state = milestoneEditor,
            onTitleChanged = viewModel::onMilestoneTitleChanged,
            onDismiss = viewModel::dismissMilestoneEditor,
            onSave = viewModel::saveMilestone
        )
    }

    val pendingDeleteGoal = uiState.goalPendingDeletion
    if (pendingDeleteGoal != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissDeleteGoal,
            title = { Text("Delete goal?") },
            text = {
                Text("Remove \"${pendingDeleteGoal.title}\" and all of its milestones?")
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmDeleteGoal) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissDeleteGoal) {
                    Text("Cancel")
                }
            }
        )
    }

    val pendingDeleteMilestone = uiState.milestonePendingDeletion
    if (pendingDeleteMilestone != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissDeleteMilestone,
            title = { Text("Delete milestone?") },
            text = {
                Text("Remove \"${pendingDeleteMilestone.title}\" from this goal?")
            },
            confirmButton = {
                TextButton(onClick = viewModel::confirmDeleteMilestone) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissDeleteMilestone) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun GoalsTopBar(
    onBack: () -> Unit,
    onCreateClick: () -> Unit
) {
    val colors = TejasTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = TejasSpacing.screenHorizontal, vertical = TejasSpacing.md),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = CircleShape,
                color = colors.surfaceElevated,
                border = BorderStroke(1.dp, colors.borderSubtle)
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
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
            Spacer(modifier = Modifier.width(TejasSpacing.md))
            Text(
                text = "Goals",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        Surface(
            shape = CircleShape,
            color = colors.accentPrimary.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, colors.accentPrimary.copy(alpha = 0.45f))
        ) {
            IconButton(
                onClick = onCreateClick,
                modifier = Modifier.defaultMinSize(
                    minWidth = TejasSpacing.minTouchTarget,
                    minHeight = TejasSpacing.minTouchTarget
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "New Goal",
                    tint = colors.accentPrimary
                )
            }
        }
    }
}

@Composable
private fun GoalsOverviewCard(uiState: GoalUiState) {
    val colors = TejasTheme.colors
    val progressFraction = (uiState.averageProgressPercent / 100f).coerceIn(0f, 1f)

    SpatialGlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentGlowBorder = uiState.activeGoalsCount > 0 && uiState.averageProgressPercent == 100
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Goals Overview",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(TejasSpacing.xxs))
                Text(
                    text = "${uiState.activeGoalsCount} active · ${uiState.completedGoalsCount} completed",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${uiState.averageProgressPercent}%",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = colors.accentPrimary
                )
                Text(
                    text = "${uiState.totalGoalsCount} total",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(TejasSpacing.md))

        LinearProgressIndicator(
            progress = { progressFraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape),
            color = colors.accentPrimary,
            trackColor = colors.borderSubtle.copy(alpha = 0.65f)
        )

        Spacer(modifier = Modifier.height(TejasSpacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val upcoming = uiState.upcomingTargetGoal
            Text(
                text = if (upcoming?.goal?.targetEpochDay != null) {
                    "Next target: ${upcoming.goal.title} (${formatEpochDayShort(upcoming.goal.targetEpochDay)})"
                } else {
                    "No upcoming target dates"
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (uiState.overdueGoalsCount > 0) {
                Spacer(modifier = Modifier.width(TejasSpacing.sm))
                Text(
                    text = "${uiState.overdueGoalsCount} overdue",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun GoalFilterRow(
    selectedFilter: GoalFilter,
    onFilterSelected: (GoalFilter) -> Unit
) {
    val colors = TejasTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
    ) {
        GoalFilter.entries.forEach { filter ->
            val selected = filter == selectedFilter
            Surface(
                onClick = { onFilterSelected(filter) },
                modifier = Modifier.defaultMinSize(minHeight = 36.dp),
                shape = CircleShape,
                color = if (selected) colors.accentPrimary.copy(alpha = 0.18f) else colors.surfaceContainer,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (selected) colors.accentPrimary else colors.borderSubtle
                )
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = TejasSpacing.md, vertical = TejasSpacing.xs)
                ) {
                    Text(
                        text = filter.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) colors.accentPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun GoalCategoryFilterRow(
    selectedCategory: GoalCategory?,
    onCategorySelected: (GoalCategory?) -> Unit
) {
    val colors = TejasTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
    ) {
        GoalCategory.entries.forEach { category ->
            val selected = category == selectedCategory
            Surface(
                onClick = { onCategorySelected(category) },
                modifier = Modifier.defaultMinSize(minHeight = 32.dp),
                shape = TejasShapeTokens.ChipShape,
                color = if (selected) {
                    colors.accentSecondary.copy(alpha = 0.20f)
                } else {
                    colors.surfaceContainer.copy(alpha = 0.7f)
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = if (selected) colors.accentSecondary else colors.borderSubtle
                )
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = category.displayName(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) colors.accentSecondary else colors.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun GoalCard(
    model: GoalCardModel,
    onClick: () -> Unit,
    onToggleComplete: () -> Unit
) {
    val colors = TejasTheme.colors
    val goal = model.goal
    val progress = model.progress
    val isCompleted = goal.status == GoalStatus.COMPLETED

    SpatialGlassCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        accentGlowBorder = isCompleted
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = goal.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(TejasSpacing.xxs))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
                ) {
                    Text(
                        text = goal.category.displayName(),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    Text(
                        text = when {
                            progress.isOverdue -> "Overdue"
                            goal.status == GoalStatus.COMPLETED -> "Completed"
                            goal.status == GoalStatus.PAUSED -> "Paused"
                            else -> "Active"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = when {
                            progress.isOverdue -> MaterialTheme.colorScheme.error
                            goal.status == GoalStatus.COMPLETED -> colors.success
                            goal.status == GoalStatus.PAUSED -> colors.warning
                            else -> colors.accentPrimary
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.width(TejasSpacing.sm))

            Surface(
                onClick = onToggleComplete,
                shape = CircleShape,
                color = if (isCompleted) colors.success.copy(alpha = 0.16f) else colors.surfaceElevated,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isCompleted) colors.success else colors.borderSubtle
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = TejasSpacing.md, vertical = TejasSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isCompleted) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Completed",
                            tint = colors.success,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(TejasSpacing.xs))
                    }
                    Text(
                        text = "${progress.progressPercent}%",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isCompleted) colors.success else colors.accentPrimary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(TejasSpacing.md))

        LinearProgressIndicator(
            progress = { (progress.progressPercent / 100f).coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(CircleShape),
            color = if (isCompleted) colors.success else colors.accentPrimary,
            trackColor = colors.borderSubtle.copy(alpha = 0.6f)
        )

        Spacer(modifier = Modifier.height(TejasSpacing.sm))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (goal.progressMode == GoalProgressMode.MILESTONE) {
                    "${progress.completedMilestones}/${progress.totalMilestones} milestones"
                } else {
                    "Manual progress"
                },
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )

            if (goal.targetEpochDay != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Event,
                        contentDescription = null,
                        tint = if (progress.isOverdue) MaterialTheme.colorScheme.error else colors.textSecondary,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(TejasSpacing.xxs))
                    Text(
                        text = "Target ${formatEpochDayShort(goal.targetEpochDay)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (progress.isOverdue) MaterialTheme.colorScheme.error else colors.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun GoalsEmptyStateCard(
    title: String,
    subtitle: String,
    showCreateButton: Boolean,
    onCreateClick: () -> Unit
) {
    val colors = TejasTheme.colors
    SpatialGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = TejasSpacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
        ) {
            Icon(
                imageVector = Icons.Rounded.Flag,
                contentDescription = null,
                tint = colors.accentPrimary,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
            if (showCreateButton) {
                Spacer(modifier = Modifier.height(TejasSpacing.xs))
                TejasPrimaryButton(
                    text = "Add Goal",
                    onClick = onCreateClick
                )
            }
        }
    }
}

internal fun GoalCategory.displayName(): String = when (this) {
    GoalCategory.CAREER -> "Career"
    GoalCategory.HEALTH -> "Health"
    GoalCategory.FINANCE -> "Finance"
    GoalCategory.LEARNING -> "Learning"
    GoalCategory.PERSONAL -> "Personal"
    GoalCategory.OTHER -> "Other"
}

internal fun formatEpochDayShort(epochDay: Long): String {
    val date = LocalDate.ofEpochDay(epochDay)
    return date.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()))
}

