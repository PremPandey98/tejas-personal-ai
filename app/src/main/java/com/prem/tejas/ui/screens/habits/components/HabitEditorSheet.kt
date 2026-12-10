package com.prem.tejas.ui.screens.habits.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.prem.tejas.domain.model.HabitCategory
import com.prem.tejas.domain.model.HabitScheduleType
import com.prem.tejas.ui.components.TejasPrimaryButton
import com.prem.tejas.ui.components.TejasSecondaryButton
import com.prem.tejas.ui.components.TejasTextField
import com.prem.tejas.ui.screens.habits.HabitEditorState
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HabitEditorSheet(
    editorState: HabitEditorState,
    onTitleChanged: (String) -> Unit,
    onDescriptionChanged: (String) -> Unit,
    onCategoryChanged: (HabitCategory) -> Unit,
    onScheduleTypeChanged: (HabitScheduleType) -> Unit,
    onWeekdayToggled: (DayOfWeek) -> Unit,
    onDailyTargetChanged: (Int) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    onDeleteRequest: (() -> Unit)? = null
) {
    val colors = TejasTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
                text = if (editorState.isEditing) "Edit Habit" else "New Habit",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )

            TejasTextField(
                value = editorState.title,
                onValueChange = onTitleChanged,
                label = "Habit title",
                placeholder = "Drink water, read, meditate...",
                isError = editorState.titleError != null,
                supportingText = editorState.titleError,
                singleLine = true
            )

            TejasTextField(
                value = editorState.description,
                onValueChange = onDescriptionChanged,
                label = "Description (optional)",
                placeholder = "Notes or motivation",
                singleLine = false
            )

            Text(
                text = "Category",
                style = MaterialTheme.typography.labelLarge,
                color = colors.mutedLavender
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
            ) {
                HabitCategory.entries.forEach { category ->
                    HabitOptionChip(
                        label = category.displayName(),
                        selected = editorState.category == category,
                        accentColor = if (category == HabitCategory.HEALTH ||
                            category == HabitCategory.FITNESS
                        ) {
                            colors.brandCyan
                        } else {
                            colors.electricPurple
                        },
                        onClick = { onCategoryChanged(category) }
                    )
                }
            }

            Text(
                text = "Schedule",
                style = MaterialTheme.typography.labelLarge,
                color = colors.mutedLavender
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
            ) {
                HabitScheduleType.entries.forEach { type ->
                    HabitOptionChip(
                        label = if (type == HabitScheduleType.DAILY) "Daily" else "Weekly",
                        selected = editorState.scheduleType == type,
                        accentColor = colors.brandCyan,
                        onClick = { onScheduleTypeChanged(type) }
                    )
                }
            }

            if (editorState.scheduleType == HabitScheduleType.WEEKLY) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    DayOfWeek.entries.forEach { day ->
                        val selected = day in editorState.selectedWeekdays
                        Surface(
                            onClick = { onWeekdayToggled(day) },
                            modifier = Modifier.size(40.dp),
                            shape = CircleShape,
                            color = if (selected) {
                                colors.brandCyan.copy(alpha = 0.22f)
                            } else {
                                colors.surfaceContainerHigh
                            },
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (selected) {
                                    colors.brandCyan
                                } else {
                                    colors.glassBorderPurple.copy(alpha = 0.4f)
                                }
                            )
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = day.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) {
                                        colors.brandCyan
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Daily target stepper
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Daily target",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Completions needed per scheduled day",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.mutedLavender
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colors.surfaceContainerHigh,
                        border = BorderStroke(1.dp, colors.glassBorderPurple.copy(alpha = 0.45f))
                    ) {
                        IconButton(
                            onClick = { onDailyTargetChanged(-1) },
                            enabled = editorState.dailyTarget > 1
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Remove,
                                contentDescription = "Decrease target",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Text(
                        text = editorState.dailyTarget.toString(),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.brandCyan,
                        modifier = Modifier.padding(horizontal = TejasSpacing.sm)
                    )
                    Surface(
                        shape = CircleShape,
                        color = colors.surfaceContainerHigh,
                        border = BorderStroke(1.dp, colors.brandCyan.copy(alpha = 0.45f))
                    ) {
                        IconButton(onClick = { onDailyTargetChanged(1) }) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Increase target",
                                tint = colors.brandCyan
                            )
                        }
                    }
                }
            }

            if (editorState.isEditing) {
                Text(
                    text = "Schedule changes take effect starting tomorrow to preserve today's progress and historical streaks.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.mutedLavender
                )
            }

            if (editorState.scheduleError != null) {
                Text(
                    text = editorState.scheduleError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(TejasSpacing.xs))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
            ) {
                TejasSecondaryButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
                TejasPrimaryButton(
                    text = if (editorState.isEditing) "Save" else "Create",
                    onClick = onSave,
                    enabled = !editorState.isSaving,
                    modifier = Modifier.weight(1f)
                )
            }

            if (onDeleteRequest != null) {
                TextButton(
                    onClick = onDeleteRequest,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text(
                        text = "Delete Habit",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun HabitOptionChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    val colors = TejasTheme.colors
    Surface(
        onClick = onClick,
        modifier = Modifier.defaultMinSize(minHeight = 40.dp),
        shape = TejasShapeTokens.ChipShape,
        color = if (selected) accentColor.copy(alpha = 0.2f) else colors.surfaceContainerHigh,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) accentColor else colors.glassBorderPurple.copy(alpha = 0.4f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = TejasSpacing.md, vertical = TejasSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

fun HabitCategory.displayName(): String = when (this) {
    HabitCategory.HEALTH -> "Health"
    HabitCategory.FITNESS -> "Fitness"
    HabitCategory.MINDFULNESS -> "Mindfulness"
    HabitCategory.LEARNING -> "Learning"
    HabitCategory.PRODUCTIVITY -> "Productivity"
    HabitCategory.OTHER -> "Other"
}

