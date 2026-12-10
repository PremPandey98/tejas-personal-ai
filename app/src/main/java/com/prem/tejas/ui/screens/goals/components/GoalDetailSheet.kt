package com.prem.tejas.ui.screens.goals.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.prem.tejas.domain.model.GoalMilestone
import com.prem.tejas.domain.model.GoalProgressMode
import com.prem.tejas.domain.model.GoalStatus
import com.prem.tejas.ui.components.TejasPrimaryButton
import com.prem.tejas.ui.components.TejasSecondaryButton
import com.prem.tejas.ui.components.TejasTextField
import com.prem.tejas.ui.screens.goals.GoalCardModel
import com.prem.tejas.ui.screens.goals.MilestoneEditorState
import com.prem.tejas.ui.screens.goals.displayName
import com.prem.tejas.ui.screens.goals.formatEpochDayShort
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalDetailSheet(
    model: GoalCardModel,
    onDismiss: () -> Unit,
    onEditGoal: () -> Unit,
    onDeleteGoal: () -> Unit,
    onMarkCompleted: () -> Unit,
    onReopenGoal: () -> Unit,
    onTogglePause: () -> Unit,
    onManualProgressStep: (Int) -> Unit,
    onAddMilestone: () -> Unit,
    onToggleMilestone: (GoalMilestone) -> Unit,
    onEditMilestone: (GoalMilestone) -> Unit,
    onDeleteMilestone: (GoalMilestone) -> Unit
) {
    val colors = TejasTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val goal = model.goal
    val progress = model.progress

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = TejasShapeTokens.SheetShape,
        containerColor = colors.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = TejasSpacing.lg, vertical = TejasSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(TejasSpacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = goal.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(TejasSpacing.xxs))
                    Text(
                        text = buildString {
                            append(goal.category.displayName())
                            append(" · Start ")
                            append(formatEpochDayShort(goal.startEpochDay))
                            if (goal.targetEpochDay != null) {
                                append(" · Target ")
                                append(formatEpochDayShort(goal.targetEpochDay))
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }

                IconButton(onClick = onEditGoal) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit Goal",
                        tint = colors.accentPrimary
                    )
                }
            }

            if (goal.description.isNotBlank()) {
                Text(
                    text = goal.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }

            Surface(
                shape = TejasShapeTokens.CardShape,
                color = colors.surfaceElevated,
                border = BorderStroke(1.dp, colors.borderSubtle)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(TejasSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Progress",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textSecondary
                        )
                        Text(
                            text = "${progress.progressPercent}%",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (goal.status == GoalStatus.COMPLETED) colors.success else colors.accentPrimary
                        )
                    }

                    LinearProgressIndicator(
                        progress = { (progress.progressPercent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = if (goal.status == GoalStatus.COMPLETED) colors.success else colors.accentPrimary,
                        trackColor = colors.borderSubtle.copy(alpha = 0.6f)
                    )

                    if (goal.progressMode == GoalProgressMode.MANUAL) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { onManualProgressStep(-10) },
                                enabled = goal.manualProgress > 0
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Decrease 10%")
                            }
                            Text(
                                text = "Adjust",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textSecondary
                            )
                            IconButton(
                                onClick = { onManualProgressStep(10) },
                                enabled = goal.manualProgress < 100
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Increase 10%")
                            }
                        }
                    }
                }
            }

            // Status actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
            ) {
                if (goal.status == GoalStatus.COMPLETED) {
                    TejasPrimaryButton(
                        text = "Reopen Goal",
                        onClick = onReopenGoal,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    TejasPrimaryButton(
                        text = "Mark Completed",
                        onClick = onMarkCompleted,
                        modifier = Modifier.weight(1f)
                    )
                    TejasSecondaryButton(
                        text = if (goal.status == GoalStatus.PAUSED) "Resume" else "Pause",
                        onClick = onTogglePause,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Milestones section
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Milestones (${progress.completedMilestones}/${progress.totalMilestones})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                TextButton(onClick = onAddMilestone) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(TejasSpacing.xs))
                    Text("Add Milestone")
                }
            }

            if (model.milestones.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = TejasShapeTokens.CardShape,
                    color = colors.surfaceElevated.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, colors.borderSubtle)
                ) {
                    Text(
                        text = "No milestones yet. Add steps to track milestone progress.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(TejasSpacing.md)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)) {
                    model.milestones.forEach { milestone ->
                        MilestoneRow(
                            milestone = milestone,
                            onToggle = { onToggleMilestone(milestone) },
                            onEdit = { onEditMilestone(milestone) },
                            onDelete = { onDeleteMilestone(milestone) }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                TextButton(onClick = onDeleteGoal) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(TejasSpacing.xs))
                    Text(
                        text = "Delete Goal",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            Spacer(modifier = Modifier.height(TejasSpacing.lg))
        }
    }
}

@Composable
private fun MilestoneRow(
    milestone: GoalMilestone,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = TejasTheme.colors
    Surface(
        onClick = onToggle,
        modifier = Modifier.fillMaxWidth(),
        shape = TejasShapeTokens.InputShape,
        color = colors.surfaceElevated,
        border = BorderStroke(
            width = 1.dp,
            color = if (milestone.isCompleted) colors.success.copy(alpha = 0.55f) else colors.borderSubtle
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TejasSpacing.md, vertical = TejasSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = if (milestone.isCompleted) colors.success else colors.surfaceContainer,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (milestone.isCompleted) colors.success else colors.borderSubtle
                ),
                modifier = Modifier.size(24.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (milestone.isCompleted) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Completed",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(TejasSpacing.md))

            Text(
                text = milestone.title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    textDecoration = if (milestone.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                ),
                color = if (milestone.isCompleted) colors.textSecondary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )

            IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Edit Milestone",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Delete Milestone",
                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun MilestoneEditorDialog(
    state: MilestoneEditorState,
    onTitleChanged: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (state.isEditing) "Edit Milestone" else "Add Milestone")
        },
        text = {
            TejasTextField(
                value = state.title,
                onValueChange = onTitleChanged,
                label = "Milestone title",
                placeholder = "e.g., Complete 10k training run",
                isError = state.titleError != null,
                supportingText = state.titleError
            )
        },
        confirmButton = {
            TextButton(
                onClick = onSave,
                enabled = !state.isSaving
            ) {
                Text(if (state.isEditing) "Save" else "Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

