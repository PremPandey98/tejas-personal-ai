package com.prem.tejas.ui.screens.tasks.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.prem.tejas.domain.model.TaskPriority
import com.prem.tejas.ui.components.TejasPrimaryButton
import com.prem.tejas.ui.components.TejasSecondaryButton
import com.prem.tejas.ui.components.TejasTextField
import com.prem.tejas.ui.screens.tasks.TaskEditorState
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskEditorSheet(
    editorState: TaskEditorState,
    onTitleChanged: (String) -> Unit,
    onDescriptionChanged: (String) -> Unit,
    onPriorityChanged: (TaskPriority) -> Unit,
    onDueDateChanged: (Long?) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    onDeleteRequest: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showDatePicker by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = TejasShapeTokens.SheetShape,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TejasSpacing.screenHorizontal)
                .padding(bottom = TejasSpacing.xl)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (editorState.isEditing) "Edit Task" else "New Task",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (editorState.isEditing && onDeleteRequest != null) {
                    TextButton(onClick = onDeleteRequest) {
                        Text(
                            text = "Delete",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(TejasSpacing.md))

            TejasTextField(
                value = editorState.title,
                onValueChange = onTitleChanged,
                label = "Task title *",
                placeholder = "e.g., Review TEJAS architecture",
                supportingText = editorState.titleError,
                isError = editorState.titleError != null,
                singleLine = true
            )

            Spacer(modifier = Modifier.height(TejasSpacing.md))

            TejasTextField(
                value = editorState.description,
                onValueChange = onDescriptionChanged,
                label = "Description (optional)",
                placeholder = "Add details or notes...",
                singleLine = false
            )

            Spacer(modifier = Modifier.height(TejasSpacing.lg))

            Text(
                text = "Priority",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(TejasSpacing.sm))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
            ) {
                TaskPriority.entries.forEach { priority ->
                    PriorityOptionChip(
                        label = priority.name.lowercase().replaceFirstChar { it.uppercase() },
                        selected = editorState.priority == priority,
                        onClick = { onPriorityChanged(priority) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(TejasSpacing.lg))

            Text(
                text = "Due Date (optional)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(TejasSpacing.sm))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
            ) {
                Surface(
                    onClick = { showDatePicker = true },
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = TejasSpacing.minTouchTarget),
                    shape = TejasShapeTokens.InputShape,
                    color = TejasTheme.colors.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier.padding(
                            horizontal = TejasSpacing.lg,
                            vertical = TejasSpacing.md
                        ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarToday,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(TejasSpacing.sm))
                        Text(
                            text = editorState.dueAtMillis?.let { formatDueDate(it) } ?: "Select due date",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (editorState.dueAtMillis != null) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                TejasTheme.colors.mutedLavender
                            }
                        )
                    }
                }
                if (editorState.dueAtMillis != null) {
                    IconButton(
                        onClick = { onDueDateChanged(null) },
                        modifier = Modifier.defaultMinSize(
                            minWidth = TejasSpacing.minTouchTarget,
                            minHeight = TejasSpacing.minTouchTarget
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear due date",
                            tint = TejasTheme.colors.mutedLavender
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(TejasSpacing.xl))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(TejasSpacing.md)
            ) {
                TejasSecondaryButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
                TejasPrimaryButton(
                    text = if (editorState.isEditing) "Update" else "Save Task",
                    onClick = onSave,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = editorState.dueAtMillis
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDueDateChanged(datePickerState.selectedDateMillis)
                        showDatePicker = false
                    }
                ) {
                    Text("Set Date")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun PriorityOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    Surface(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = TejasSpacing.minTouchTarget),
        shape = TejasShapeTokens.ButtonShape,
        color = if (selected) colors.purpleSurface else colors.surfaceContainer.copy(alpha = 0.6f),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.primary else colors.mutedLavender
            )
        }
    }
}

