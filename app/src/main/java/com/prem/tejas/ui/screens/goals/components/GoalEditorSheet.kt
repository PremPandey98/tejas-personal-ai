package com.prem.tejas.ui.screens.goals.components

import android.app.DatePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Event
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.prem.tejas.domain.model.GoalCategory
import com.prem.tejas.domain.model.GoalProgressMode
import com.prem.tejas.ui.components.TejasPrimaryButton
import com.prem.tejas.ui.components.TejasSecondaryButton
import com.prem.tejas.ui.components.TejasTextField
import com.prem.tejas.ui.screens.goals.GoalEditorState
import com.prem.tejas.ui.screens.goals.displayName
import com.prem.tejas.ui.screens.goals.formatEpochDayShort
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalEditorSheet(
    state: GoalEditorState,
    onTitleChanged: (String) -> Unit,
    onDescriptionChanged: (String) -> Unit,
    onCategoryChanged: (GoalCategory) -> Unit,
    onProgressModeChanged: (GoalProgressMode) -> Unit,
    onManualProgressChanged: (Int) -> Unit,
    onStartEpochDayChanged: (Long) -> Unit,
    onTargetEpochDayChanged: (Long?) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    val colors = TejasTheme.colors
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun showDatePicker(initialEpochDay: Long, onDatePicked: (Long) -> Unit) {
        val initial = LocalDate.ofEpochDay(initialEpochDay)
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                onDatePicked(LocalDate.of(year, month + 1, dayOfMonth).toEpochDay())
            },
            initial.year,
            initial.monthValue - 1,
            initial.dayOfMonth
        ).show()
    }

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
            Text(
                text = if (state.isEditing) "Edit Goal" else "New Goal",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            TejasTextField(
                value = state.title,
                onValueChange = onTitleChanged,
                label = "Goal title",
                placeholder = "e.g., Run a half marathon",
                isError = state.titleError != null,
                supportingText = state.titleError
            )

            TejasTextField(
                value = state.description,
                onValueChange = onDescriptionChanged,
                label = "Description (optional)",
                placeholder = "Why this goal matters",
                singleLine = false
            )

            Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.xs)) {
                Text(
                    text = "Category",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
                ) {
                    GoalCategory.entries.forEach { category ->
                        val selected = category == state.category
                        Surface(
                            onClick = { onCategoryChanged(category) },
                            modifier = Modifier.defaultMinSize(minHeight = 32.dp),
                            shape = TejasShapeTokens.ChipShape,
                            color = if (selected) colors.accentSecondary.copy(alpha = 0.22f) else colors.surfaceElevated,
                            border = BorderStroke(
                                1.dp,
                                if (selected) colors.accentSecondary else colors.borderSubtle
                            )
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = TejasSpacing.md, vertical = TejasSpacing.xs)
                            ) {
                                Text(
                                    text = category.displayName(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) colors.accentSecondary else colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.xs)) {
                Text(
                    text = "Progress Tracking",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
                ) {
                    GoalProgressMode.entries.forEach { mode ->
                        val selected = mode == state.progressMode
                        Surface(
                            onClick = { onProgressModeChanged(mode) },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 40.dp),
                            shape = TejasShapeTokens.ChipShape,
                            color = if (selected) colors.accentPrimary.copy(alpha = 0.18f) else colors.surfaceElevated,
                            border = BorderStroke(
                                1.dp,
                                if (selected) colors.accentPrimary else colors.borderSubtle
                            )
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (mode == GoalProgressMode.MILESTONE) "Milestones" else "Manual (%)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) colors.accentPrimary else colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }

            if (state.progressMode == GoalProgressMode.MANUAL) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Manual progress",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textSecondary
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = colors.surfaceElevated,
                            border = BorderStroke(1.dp, colors.borderSubtle)
                        ) {
                            IconButton(
                                onClick = { onManualProgressChanged(state.manualProgress - 10) },
                                enabled = state.manualProgress > 0
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Decrease progress")
                            }
                        }
                        Text(
                            text = "${state.manualProgress}%",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = CircleShape,
                            color = colors.surfaceElevated,
                            border = BorderStroke(1.dp, colors.borderSubtle)
                        ) {
                            IconButton(
                                onClick = { onManualProgressChanged(state.manualProgress + 10) },
                                enabled = state.manualProgress < 100
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Increase progress")
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.xs)) {
                Text(
                    text = "Dates",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
                ) {
                    Surface(
                        onClick = { showDatePicker(state.startEpochDay, onStartEpochDayChanged) },
                        modifier = Modifier.weight(1f),
                        shape = TejasShapeTokens.InputShape,
                        color = colors.surfaceElevated,
                        border = BorderStroke(1.dp, colors.borderSubtle)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = TejasSpacing.md, vertical = TejasSpacing.md),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Event,
                                contentDescription = null,
                                tint = colors.accentPrimary
                            )
                            Spacer(modifier = Modifier.width(TejasSpacing.xs))
                            Column {
                                Text(
                                    text = "Start",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                                Text(
                                    text = formatEpochDayShort(state.startEpochDay),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    Surface(
                        onClick = {
                            val seed = state.targetEpochDay ?: (state.startEpochDay + 30L)
                            showDatePicker(seed) { picked -> onTargetEpochDayChanged(picked) }
                        },
                        modifier = Modifier.weight(1f),
                        shape = TejasShapeTokens.InputShape,
                        color = colors.surfaceElevated,
                        border = BorderStroke(
                            1.dp,
                            if (state.dateError != null) MaterialTheme.colorScheme.error else colors.borderSubtle
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = TejasSpacing.md, vertical = TejasSpacing.md),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Event,
                                contentDescription = null,
                                tint = colors.accentSecondary
                            )
                            Spacer(modifier = Modifier.width(TejasSpacing.xs))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Target",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                                Text(
                                    text = state.targetEpochDay?.let { formatEpochDayShort(it) } ?: "No target",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
                if (state.targetEpochDay != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { onTargetEpochDayChanged(null) }) {
                            Text("Clear target date")
                        }
                    }
                }
                if (state.dateError != null) {
                    Text(
                        text = state.dateError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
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
                    text = if (state.isEditing) "Save" else "Create",
                    onClick = onSave,
                    enabled = !state.isSaving,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(TejasSpacing.lg))
        }
    }
}

