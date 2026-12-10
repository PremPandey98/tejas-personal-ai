package com.prem.tejas.ui.screens.reminders

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.WarningAmber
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prem.tejas.ui.components.SpatialGlassCard
import com.prem.tejas.ui.components.TejasPrimaryButton
import com.prem.tejas.ui.components.TejasSecondaryButton
import com.prem.tejas.ui.screens.reminders.components.ReminderEditorSheet
import com.prem.tejas.ui.screens.reminders.components.ReminderItemCard
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme

@Composable
fun RemindersScreen(
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: ReminderViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshPermissions()
        if (!granted) {
            onShowMessage("Notifications disabled — reminders cannot alert until permission is granted.")
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions()
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is ReminderUiEvent.ShowMessage -> onShowMessage(event.message)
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
        RemindersHeader(
            onBack = onBack,
            onAddReminder = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !uiState.hasNotificationPermission) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                viewModel.onOpenCreateReminder()
            },
            modifier = Modifier.padding(top = TejasSpacing.md, bottom = TejasSpacing.md)
        )

        if (!uiState.hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            PermissionNoticeBanner(
                title = "Notification permission required",
                message = "Reminders cannot display alerts until notification permission is granted.",
                actionLabel = "Allow",
                accent = MaterialTheme.colorScheme.error,
                onActionClick = {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            )
            Spacer(modifier = Modifier.height(TejasSpacing.sm))
        }

        if (!uiState.canScheduleExactAlarms && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PermissionNoticeBanner(
                title = "Exact alarms disabled",
                message = "Using inexact fallback timing. Enable exact alarms in Settings for precise delivery.",
                actionLabel = "Settings",
                accent = TejasTheme.colors.warning,
                onActionClick = {
                    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                        data = Uri.parse("package:${context.packageName}")
                    }
                    context.startActivity(intent)
                }
            )
            Spacer(modifier = Modifier.height(TejasSpacing.sm))
        }

        ReminderSummaryRow(
            total = uiState.totalCount,
            upcoming = uiState.upcomingCount,
            overdue = uiState.overdueCount,
            completed = uiState.completedCount
        )

        Spacer(modifier = Modifier.height(TejasSpacing.md))

        ReminderFilterRow(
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

            uiState.visibleReminders.isEmpty() -> {
                RemindersEmptyState(
                    filter = uiState.selectedFilter,
                    onCreateReminder = viewModel::onOpenCreateReminder,
                    modifier = Modifier.fillMaxSize()
                )
            }

            else -> {
                val now = System.currentTimeMillis()
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = TejasSpacing.xl),
                    verticalArrangement = Arrangement.spacedBy(TejasSpacing.md)
                ) {
                    items(
                        items = uiState.visibleReminders,
                        key = { it.id }
                    ) { reminder ->
                        ReminderItemCard(
                            reminder = reminder,
                            isOverdue = !reminder.isCompleted && reminder.triggerAtMillis <= now,
                            onToggleCompleted = { viewModel.onToggleReminderCompleted(reminder) },
                            onEdit = { viewModel.onOpenEditReminder(reminder) },
                            onDelete = { viewModel.onRequestDeleteReminder(reminder) }
                        )
                    }
                }
            }
        }
    }

    val editor = uiState.editorState
    if (editor != null) {
        val editingReminder = uiState.allReminders.firstOrNull { it.id == editor.editingReminderId }
        ReminderEditorSheet(
            editorState = editor,
            onTitleChanged = viewModel::onEditorTitleChanged,
            onNotesChanged = viewModel::onEditorNotesChanged,
            onDateChanged = viewModel::onEditorDateChanged,
            onTimeChanged = viewModel::onEditorTimeChanged,
            onRepeatRuleChanged = viewModel::onEditorRepeatRuleChanged,
            onSave = viewModel::onSaveReminder,
            onDismiss = viewModel::onDismissEditor,
            onDeleteRequest = editingReminder?.let { { viewModel.onRequestDeleteReminder(it) } }
        )
    }

    val pendingDelete = uiState.reminderPendingDeletion
    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = viewModel::onDismissDeleteDialog,
            title = { Text("Delete Reminder") },
            text = { Text("Are you sure you want to delete \"${pendingDelete.title}\"?") },
            confirmButton = {
                TextButton(onClick = viewModel::onConfirmDeleteReminder) {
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
private fun RemindersHeader(
    onBack: () -> Unit,
    onAddReminder: () -> Unit,
    modifier: Modifier = Modifier
) {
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
                text = "My Reminders",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        Surface(
            onClick = onAddReminder,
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
private fun PermissionNoticeBanner(
    title: String,
    message: String,
    actionLabel: String,
    accent: Color,
    onActionClick: () -> Unit
) {
    SpatialGlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(TejasSpacing.md)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(TejasSpacing.sm))
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        color = accent
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = TejasTheme.colors.mutedLavender
                    )
                }
            }
            Spacer(modifier = Modifier.width(TejasSpacing.sm))
            TejasSecondaryButton(
                text = actionLabel,
                onClick = onActionClick
            )
        }
    }
}

@Composable
private fun ReminderSummaryRow(
    total: Int,
    upcoming: Int,
    overdue: Int,
    completed: Int
) {
    val colors = TejasTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs)
    ) {
        ReminderStatCard("Total", total, MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
        ReminderStatCard("Upcoming", upcoming, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
        ReminderStatCard("Overdue", overdue, MaterialTheme.colorScheme.error, Modifier.weight(1f))
        ReminderStatCard("Done", completed, colors.success, Modifier.weight(1f))
    }
}

@Composable
private fun ReminderStatCard(
    label: String,
    count: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    SpatialGlassCard(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = TejasSpacing.sm, vertical = TejasSpacing.md)
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = accent
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TejasTheme.colors.mutedLavender
        )
    }
}

@Composable
private fun ReminderFilterRow(
    selectedFilter: ReminderFilter,
    onFilterSelected: (ReminderFilter) -> Unit
) {
    val colors = TejasTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
    ) {
        ReminderFilter.entries.forEach { filter ->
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
private fun RemindersEmptyState(
    filter: ReminderFilter,
    onCreateReminder: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    val message = when (filter) {
        ReminderFilter.ALL -> "No reminders yet. Schedule your first reminder with notifications."
        ReminderFilter.UPCOMING -> "No upcoming reminders scheduled."
        ReminderFilter.COMPLETED -> "No completed reminders yet."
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
                imageVector = Icons.Rounded.NotificationsActive,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(40.dp)
                    .align(Alignment.CenterHorizontally)
            )
            Spacer(modifier = Modifier.height(TejasSpacing.md))
            Text(
                text = "My Reminders",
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
            if (filter != ReminderFilter.COMPLETED) {
                Spacer(modifier = Modifier.height(TejasSpacing.lg))
                TejasPrimaryButton(
                    text = "Create Reminder",
                    onClick = onCreateReminder,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

