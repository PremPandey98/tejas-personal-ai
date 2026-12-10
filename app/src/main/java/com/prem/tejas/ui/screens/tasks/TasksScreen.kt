package com.prem.tejas.ui.screens.tasks

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prem.tejas.ui.components.SpatialGlassCard
import com.prem.tejas.ui.components.TejasPrimaryButton
import com.prem.tejas.ui.screens.tasks.components.TaskEditorSheet
import com.prem.tejas.ui.screens.tasks.components.TaskItemCard
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme

@Composable
fun TasksScreen(
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: TaskViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is TaskUiEvent.ShowMessage -> onShowMessage(event.message)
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
        TasksHeader(
            onBack = onBack,
            onAddTask = viewModel::onOpenCreateTask,
            modifier = Modifier.padding(top = TejasSpacing.md, bottom = TejasSpacing.md)
        )

        TaskSummaryRow(
            total = uiState.totalCount,
            pending = uiState.pendingCount,
            completed = uiState.completedCount
        )

        Spacer(modifier = Modifier.height(TejasSpacing.md))

        TaskFilterRow(
            selectedFilter = uiState.selectedFilter,
            onFilterSelected = viewModel::onFilterSelected
        )

        Spacer(modifier = Modifier.height(TejasSpacing.md))

        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            uiState.visibleTasks.isEmpty() -> {
                TasksEmptyState(
                    filter = uiState.selectedFilter,
                    onCreateTask = viewModel::onOpenCreateTask,
                    modifier = Modifier.fillMaxSize()
                )
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = TejasSpacing.xl),
                    verticalArrangement = Arrangement.spacedBy(TejasSpacing.md)
                ) {
                    items(
                        items = uiState.visibleTasks,
                        key = { it.id }
                    ) { task ->
                        TaskItemCard(
                            task = task,
                            onToggleCompleted = { viewModel.onToggleTaskCompleted(task) },
                            onEdit = { viewModel.onOpenEditTask(task) },
                            onDelete = { viewModel.onRequestDeleteTask(task) }
                        )
                    }
                }
            }
        }
    }

    val editor = uiState.editorState
    if (editor != null) {
        val editingTask = uiState.allTasks.firstOrNull { it.id == editor.editingTaskId }
        TaskEditorSheet(
            editorState = editor,
            onTitleChanged = viewModel::onEditorTitleChanged,
            onDescriptionChanged = viewModel::onEditorDescriptionChanged,
            onPriorityChanged = viewModel::onEditorPriorityChanged,
            onDueDateChanged = viewModel::onEditorDueDateChanged,
            onSave = viewModel::onSaveTask,
            onDismiss = viewModel::onDismissEditor,
            onDeleteRequest = editingTask?.let { { viewModel.onRequestDeleteTask(it) } }
        )
    }

    val pendingDelete = uiState.taskPendingDeletion
    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = viewModel::onDismissDeleteDialog,
            title = { Text("Delete Task") },
            text = { Text("Are you sure you want to delete \"${pendingDelete.title}\"?") },
            confirmButton = {
                TextButton(onClick = viewModel::onConfirmDeleteTask) {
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
private fun TasksHeader(
    onBack: () -> Unit,
    onAddTask: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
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
            Spacer(modifier = Modifier.width(TejasSpacing.xs))
            Text(
                text = "My Tasks",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        Surface(
            onClick = onAddTask,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.defaultMinSize(
                minWidth = TejasSpacing.minTouchTarget,
                minHeight = TejasSpacing.minTouchTarget
            )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = TejasSpacing.lg, vertical = TejasSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(TejasSpacing.xs))
                Text(
                    text = "Add",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    }
}

@Composable
private fun TaskSummaryRow(
    total: Int,
    pending: Int,
    completed: Int
) {
    val colors = TejasTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
    ) {
        SummaryStatCard(
            label = "Total",
            count = total,
            accent = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        SummaryStatCard(
            label = "Pending",
            count = pending,
            accent = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f)
        )
        SummaryStatCard(
            label = "Completed",
            count = completed,
            accent = colors.success,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SummaryStatCard(
    label: String,
    count: Int,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    SpatialGlassCard(
        modifier = modifier,
        contentPadding = PaddingValues(TejasSpacing.md)
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = accent
        )
        Spacer(modifier = Modifier.height(TejasSpacing.xxs))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TejasTheme.colors.mutedLavender
        )
    }
}

@Composable
private fun TaskFilterRow(
    selectedFilter: TaskFilter,
    onFilterSelected: (TaskFilter) -> Unit
) {
    val colors = TejasTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
    ) {
        TaskFilter.entries.forEach { filter ->
            val selected = filter == selectedFilter
            Surface(
                onClick = { onFilterSelected(filter) },
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 40.dp),
                shape = TejasShapeTokens.ChipShape,
                color = if (selected) colors.purpleSurface else colors.surfaceContainer.copy(alpha = 0.5f),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                )
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = filter.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) MaterialTheme.colorScheme.primary else colors.mutedLavender
                    )
                }
            }
        }
    }
}

@Composable
private fun TasksEmptyState(
    filter: TaskFilter,
    onCreateTask: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    val message = when (filter) {
        TaskFilter.ALL -> "No tasks yet. Create your first task to organize your day."
        TaskFilter.PENDING -> "No pending tasks. You're all caught up."
        TaskFilter.COMPLETED -> "No completed tasks yet."
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SpatialGlassCard(
            modifier = Modifier.fillMaxWidth(),
            accentGlowBorder = true,
            contentPadding = PaddingValues(TejasSpacing.xl)
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircleOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(40.dp)
                    .align(Alignment.CenterHorizontally)
            )
            Spacer(modifier = Modifier.height(TejasSpacing.md))
            Text(
                text = "My Tasks",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(TejasSpacing.xs))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.mutedLavender,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            if (filter != TaskFilter.COMPLETED) {
                Spacer(modifier = Modifier.height(TejasSpacing.lg))
                TejasPrimaryButton(
                    text = "Create Task",
                    onClick = onCreateTask,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

