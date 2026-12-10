package com.prem.tejas.ui.screens.calendar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Place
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prem.tejas.domain.model.CalendarEvent
import com.prem.tejas.domain.model.CalendarEventCategory
import com.prem.tejas.ui.components.SpatialGlassCard
import com.prem.tejas.ui.components.TejasPrimaryButton
import com.prem.tejas.ui.components.TejasSectionHeader
import com.prem.tejas.ui.screens.calendar.components.CalendarEventEditorSheet
import com.prem.tejas.ui.screens.calendar.components.displayName
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun CalendarScreen(
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit = {},
    focusEventId: Long? = null,
    onConsumeFocusEventId: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: CalendarViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    LaunchedEffect(focusEventId) {
        if (focusEventId != null && focusEventId > 0L) {
            viewModel.onFocusEventFromNotification(focusEventId)
            onConsumeFocusEventId()
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is CalendarUiEvent.ShowMessage -> onShowMessage(event.message)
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

    LaunchedEffect(uiState.highlightedEventId, uiState.selectedDayEvents) {
        val targetId = uiState.highlightedEventId ?: return@LaunchedEffect
        val index = uiState.selectedDayEvents.indexOfFirst { it.id == targetId }
        if (index >= 0) {
            // Item 0 is the calendar grid + section header; agenda items start at index 1
            listState.animateScrollToItem(index + 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = TejasSpacing.screenHorizontal)
    ) {
        CalendarHeader(
            onBack = onBack,
            onAddEvent = viewModel::onOpenCreateEvent,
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
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(bottom = TejasSpacing.xxl),
                verticalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
            ) {
                item(key = "month_grid") {
                    Column(verticalArrangement = Arrangement.spacedBy(TejasSpacing.md)) {
                        MonthCalendarCard(
                            uiState = uiState,
                            onPreviousMonth = viewModel::onPreviousMonth,
                            onNextMonth = viewModel::onNextMonth,
                            onTodayClicked = viewModel::onTodayClicked,
                            onDateSelected = viewModel::onDateSelected
                        )

                        val dateTitle = remember(uiState.selectedDate) {
                            uiState.selectedDate.format(
                                DateTimeFormatter.ofPattern("EEEE, dd MMM", Locale.getDefault())
                            )
                        }
                        TejasSectionHeader(
                            title = "$dateTitle (${uiState.selectedDayEvents.size})",
                            actionText = "+ Add",
                            onActionClick = viewModel::onOpenCreateEvent
                        )
                    }
                }

                if (uiState.selectedDayEvents.isEmpty()) {
                    item(key = "empty_agenda") {
                        CalendarEmptyDayCard(onAddEvent = viewModel::onOpenCreateEvent)
                    }
                } else {
                    items(
                        items = uiState.selectedDayEvents,
                        key = { it.id }
                    ) { event ->
                        CalendarAgendaItemCard(
                            event = event,
                            isHighlighted = event.id == uiState.highlightedEventId,
                            onClick = {
                                viewModel.clearHighlightedEvent()
                                viewModel.onOpenEditEvent(event)
                            }
                        )
                    }
                }
            }
        }
    }

    val editorState = uiState.editorState
    if (editorState != null) {
        val editingEvent = uiState.selectedDayEvents.firstOrNull { it.id == editorState.editingEventId }
        CalendarEventEditorSheet(
            editorState = editorState,
            onTitleChanged = viewModel::onEditorTitleChanged,
            onDescriptionChanged = viewModel::onEditorDescriptionChanged,
            onStartDateChanged = viewModel::onEditorStartDateChanged,
            onStartTimeChanged = viewModel::onEditorStartTimeChanged,
            onEndDateChanged = viewModel::onEditorEndDateChanged,
            onEndTimeChanged = viewModel::onEditorEndTimeChanged,
            onAllDayChanged = viewModel::onEditorAllDayChanged,
            onCategoryChanged = viewModel::onEditorCategoryChanged,
            onLocationChanged = viewModel::onEditorLocationChanged,
            onReminderEnabledChanged = viewModel::onEditorReminderEnabledChanged,
            onReminderMinutesChanged = viewModel::onEditorReminderMinutesChanged,
            onSave = viewModel::onSaveEvent,
            onDismiss = viewModel::onDismissEditor,
            onDeleteRequest = editingEvent?.let { target ->
                { viewModel.onRequestDeleteEvent(target) }
            }
        )
    }

    val pendingDelete = uiState.eventPendingDeletion
    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = viewModel::onDismissDeleteDialog,
            title = { Text("Delete event?") },
            text = {
                Text("Remove \"${pendingDelete.title}\" and cancel any scheduled alert?")
            },
            confirmButton = {
                TextButton(onClick = viewModel::onConfirmDeleteEvent) {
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
private fun CalendarHeader(
    onBack: () -> Unit,
    onAddEvent: () -> Unit,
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
                text = "Calendar",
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
                onClick = onAddEvent,
                modifier = Modifier.defaultMinSize(
                    minWidth = TejasSpacing.minTouchTarget,
                    minHeight = TejasSpacing.minTouchTarget
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Add Event",
                    tint = colors.brandCyan
                )
            }
        }
    }
}

@Composable
private fun MonthCalendarCard(
    uiState: CalendarUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onTodayClicked: () -> Unit,
    onDateSelected: (java.time.LocalDate) -> Unit
) {
    val colors = TejasTheme.colors
    val monthTitle = remember(uiState.visibleMonth) {
        uiState.visibleMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()))
    }

    SpatialGlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(TejasSpacing.md)
    ) {
        // Month navigation row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onPreviousMonth,
                modifier = Modifier.defaultMinSize(
                    minWidth = TejasSpacing.minTouchTarget,
                    minHeight = TejasSpacing.minTouchTarget
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronLeft,
                    contentDescription = "Previous month",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
            ) {
                Text(
                    text = monthTitle,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    onClick = onTodayClicked,
                    shape = CircleShape,
                    color = colors.brandCyan.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, colors.brandCyan.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "Today",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.brandCyan,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            IconButton(
                onClick = onNextMonth,
                modifier = Modifier.defaultMinSize(
                    minWidth = TejasSpacing.minTouchTarget,
                    minHeight = TejasSpacing.minTouchTarget
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Next month",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Spacer(modifier = Modifier.height(TejasSpacing.xs))

        // Weekday headers
        Row(modifier = Modifier.fillMaxWidth()) {
            CalendarMonthGridBuilder.WEEKDAYS.forEach { dayOfWeek ->
                Text(
                    text = dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.mutedLavender,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(TejasSpacing.xs))

        // Weeks
        val weeks = remember(uiState.monthGridCells) {
            uiState.monthGridCells.chunked(7)
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            weeks.forEach { week ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    week.forEach { cell ->
                        CalendarDayGridCell(
                            cell = cell,
                            onClick = { onDateSelected(cell.date) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDayGridCell(
    cell: CalendarDayCell,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    val containerColor = when {
        cell.isSelected -> colors.brandCyan.copy(alpha = 0.22f)
        cell.isToday -> colors.electricPurple.copy(alpha = 0.16f)
        else -> Color.Transparent
    }
    val borderStroke = when {
        cell.isSelected -> BorderStroke(1.dp, colors.brandCyan)
        cell.isToday -> BorderStroke(1.dp, colors.electricPurple.copy(alpha = 0.7f))
        else -> null
    }
    val textColor = when {
        cell.isSelected -> colors.brandCyan
        cell.isToday -> MaterialTheme.colorScheme.onSurface
        cell.isCurrentMonth -> MaterialTheme.colorScheme.onSurface
        else -> colors.mutedLavender.copy(alpha = 0.45f)
    }

    Surface(
        modifier = modifier
            .height(44.dp)
            .clip(TejasShapeTokens.ChipShape)
            .clickable(onClick = onClick),
        shape = TejasShapeTokens.ChipShape,
        color = containerColor,
        border = borderStroke
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = cell.date.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (cell.isSelected || cell.isToday) FontWeight.Bold else FontWeight.Medium
                ),
                color = textColor
            )
            if (cell.eventCategories.isNotEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    cell.eventCategories.forEach { category ->
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(categoryColor(category))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarAgendaItemCard(
    event: CalendarEvent,
    isHighlighted: Boolean,
    onClick: () -> Unit
) {
    val colors = TejasTheme.colors
    val zoneId = ZoneId.systemDefault()
    val timeLabel = remember(event, zoneId) {
        formatAgendaTimeLabel(event, zoneId)
    }
    val catColor = categoryColor(event.category)

    SpatialGlassCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        accentGlowBorder = isHighlighted,
        contentPadding = PaddingValues(TejasSpacing.md)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = event.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(TejasSpacing.sm))
            Surface(
                shape = CircleShape,
                color = catColor.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, catColor.copy(alpha = 0.45f))
            ) {
                Text(
                    text = event.category.displayName(),
                    style = MaterialTheme.typography.labelSmall,
                    color = catColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(TejasSpacing.xs))

        Text(
            text = timeLabel,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.brandCyan
        )

        if (event.description.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = event.description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.mutedLavender,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (event.location.isNotBlank() || event.reminderEnabled) {
            Spacer(modifier = Modifier.height(TejasSpacing.xs))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(TejasSpacing.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (event.location.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Place,
                            contentDescription = null,
                            tint = colors.mutedLavender,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = event.location,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.mutedLavender,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (event.reminderEnabled) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = "Reminder enabled",
                            tint = colors.brandCyan,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (event.reminderMinutesBefore == 0) {
                                "At time"
                            } else {
                                "${event.reminderMinutesBefore}m before"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.brandCyan
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarEmptyDayCard(
    onAddEvent: () -> Unit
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
                imageVector = Icons.Rounded.CalendarMonth,
                contentDescription = null,
                tint = colors.brandCyan,
                modifier = Modifier.size(32.dp)
            )
            Text(
                text = "No events scheduled",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Add a meeting, block focus time, or track an all-day event.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.mutedLavender,
                textAlign = TextAlign.Center
            )
            TejasPrimaryButton(
                text = "Add Event",
                onClick = onAddEvent
            )
        }
    }
}

@Composable
private fun categoryColor(category: CalendarEventCategory): Color {
    val colors = TejasTheme.colors
    return when (category) {
        CalendarEventCategory.PERSONAL -> colors.electricPurple
        CalendarEventCategory.WORK -> colors.brandCyan
        CalendarEventCategory.MEETING -> colors.brandBlue
        CalendarEventCategory.OTHER -> colors.lavender
    }
}

private fun formatAgendaTimeLabel(event: CalendarEvent, zoneId: ZoneId): String {
    val startZoned = Instant.ofEpochMilli(event.startTimeMillis).atZone(zoneId)
    val endZoned = Instant.ofEpochMilli(event.endTimeMillis).atZone(zoneId)
    val startDate = startZoned.toLocalDate()
    val endDate = endZoned.toLocalDate()
    val dateFormatter = DateTimeFormatter.ofPattern("dd MMM", Locale.getDefault())
    val timeFormatter = DateTimeFormatter.ofPattern("hh:mm a", Locale.getDefault())

    return if (event.isAllDay) {
        if (startDate == endDate) {
            "All day"
        } else {
            "All day • ${startDate.format(dateFormatter)} – ${endDate.format(dateFormatter)}"
        }
    } else if (startDate == endDate) {
        "${startZoned.format(timeFormatter)} – ${endZoned.format(timeFormatter)}"
    } else {
        "${startDate.format(dateFormatter)} ${startZoned.format(timeFormatter)} – " +
            "${endDate.format(dateFormatter)} ${endZoned.format(timeFormatter)}"
    }
}

