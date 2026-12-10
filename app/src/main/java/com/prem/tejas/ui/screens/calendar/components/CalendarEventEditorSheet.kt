package com.prem.tejas.ui.screens.calendar.components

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.prem.tejas.domain.model.CalendarEventCategory
import com.prem.tejas.ui.components.TejasPrimaryButton
import com.prem.tejas.ui.components.TejasSecondaryButton
import com.prem.tejas.ui.components.TejasTextField
import com.prem.tejas.ui.screens.calendar.CalendarEditorState
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val REMINDER_LEAD_OPTIONS: List<Pair<Int, String>> = listOf(
    0 to "At time",
    5 to "5m",
    10 to "10m",
    15 to "15m",
    30 to "30m",
    60 to "1h",
    1440 to "1d"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarEventEditorSheet(
    editorState: CalendarEditorState,
    onTitleChanged: (String) -> Unit,
    onDescriptionChanged: (String) -> Unit,
    onStartDateChanged: (LocalDate) -> Unit,
    onStartTimeChanged: (LocalTime) -> Unit,
    onEndDateChanged: (LocalDate) -> Unit,
    onEndTimeChanged: (LocalTime) -> Unit,
    onAllDayChanged: (Boolean) -> Unit,
    onCategoryChanged: (CalendarEventCategory) -> Unit,
    onLocationChanged: (String) -> Unit,
    onReminderEnabledChanged: (Boolean) -> Unit,
    onReminderMinutesChanged: (Int) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    onDeleteRequest: (() -> Unit)? = null
) {
    val colors = TejasTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var pickingStartDate by remember { mutableStateOf(false) }
    var pickingEndDate by remember { mutableStateOf(false) }
    var pickingStartTime by remember { mutableStateOf(false) }
    var pickingEndTime by remember { mutableStateOf(false) }

    val dateFormatter = remember { DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.getDefault()) }
    val timeFormatter = remember { DateTimeFormatter.ofPattern("hh:mm a", Locale.getDefault()) }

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
                text = if (editorState.isEditing) "Edit Event" else "New Event",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )

            TejasTextField(
                value = editorState.title,
                onValueChange = onTitleChanged,
                label = "Title",
                placeholder = "Meeting, focus block, appointment...",
                isError = editorState.titleError != null,
                supportingText = editorState.titleError,
                singleLine = true
            )

            TejasTextField(
                value = editorState.description,
                onValueChange = onDescriptionChanged,
                label = "Description (optional)",
                placeholder = "Notes or agenda details",
                singleLine = false
            )

            // All-day toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "All-day event",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Spans entire selected day(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.mutedLavender
                    )
                }
                Switch(
                    checked = editorState.isAllDay,
                    onCheckedChange = onAllDayChanged,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = colors.brandCyan
                    )
                )
            }

            // Start Date & Time
            Text(
                text = "Start",
                style = MaterialTheme.typography.labelLarge,
                color = colors.mutedLavender
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
            ) {
                PickerChip(
                    label = editorState.startDate.format(dateFormatter),
                    icon = Icons.Rounded.CalendarToday,
                    onClick = { pickingStartDate = true },
                    modifier = Modifier.weight(1f)
                )
                if (!editorState.isAllDay) {
                    PickerChip(
                        label = editorState.startTime.format(timeFormatter),
                        icon = Icons.Rounded.AccessTime,
                        onClick = { pickingStartTime = true },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // End Date & Time
            Text(
                text = "End",
                style = MaterialTheme.typography.labelLarge,
                color = colors.mutedLavender
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
            ) {
                PickerChip(
                    label = editorState.endDate.format(dateFormatter),
                    icon = Icons.Rounded.CalendarToday,
                    onClick = { pickingEndDate = true },
                    modifier = Modifier.weight(1f)
                )
                if (!editorState.isAllDay) {
                    PickerChip(
                        label = editorState.endTime.format(timeFormatter),
                        icon = Icons.Rounded.AccessTime,
                        onClick = { pickingEndTime = true },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (editorState.timeRangeError != null) {
                Text(
                    text = editorState.timeRangeError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            // Category chips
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
                CalendarEventCategory.entries.forEach { category ->
                    val selected = editorState.category == category
                    SelectableOptionChip(
                        label = category.displayName(),
                        selected = selected,
                        accentColor = if (category == CalendarEventCategory.MEETING ||
                            category == CalendarEventCategory.WORK
                        ) {
                            colors.brandCyan
                        } else {
                            colors.electricPurple
                        },
                        onClick = { onCategoryChanged(category) }
                    )
                }
            }

            TejasTextField(
                value = editorState.location,
                onValueChange = onLocationChanged,
                label = "Location (optional)",
                placeholder = "Room, address, or link",
                singleLine = true
            )

            // Reminder toggle & lead time
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Event notification",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Alert before event starts",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.mutedLavender
                    )
                }
                Switch(
                    checked = editorState.reminderEnabled,
                    onCheckedChange = onReminderEnabledChanged,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = colors.brandCyan
                    )
                )
            }

            if (editorState.reminderEnabled) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
                ) {
                    REMINDER_LEAD_OPTIONS.forEach { (minutes, label) ->
                        SelectableOptionChip(
                            label = label,
                            selected = editorState.reminderMinutesBefore == minutes,
                            accentColor = colors.brandCyan,
                            onClick = { onReminderMinutesChanged(minutes) }
                        )
                    }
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
                        text = "Delete Event",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }

    if (pickingStartDate) {
        CalendarDatePickerDialog(
            initialDate = editorState.startDate,
            onDateSelected = {
                onStartDateChanged(it)
                pickingStartDate = false
            },
            onDismiss = { pickingStartDate = false }
        )
    }

    if (pickingEndDate) {
        CalendarDatePickerDialog(
            initialDate = editorState.endDate,
            onDateSelected = {
                onEndDateChanged(it)
                pickingEndDate = false
            },
            onDismiss = { pickingEndDate = false }
        )
    }

    if (pickingStartTime) {
        CalendarTimePickerDialog(
            initialTime = editorState.startTime,
            onTimeSelected = {
                onStartTimeChanged(it)
                pickingStartTime = false
            },
            onDismiss = { pickingStartTime = false }
        )
    }

    if (pickingEndTime) {
        CalendarTimePickerDialog(
            initialTime = editorState.endTime,
            onTimeSelected = {
                onEndTimeChanged(it)
                pickingEndTime = false
            },
            onDismiss = { pickingEndTime = false }
        )
    }
}

@Composable
private fun PickerChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    Surface(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = TejasSpacing.minTouchTarget),
        shape = TejasShapeTokens.ChipShape,
        color = colors.surfaceContainerHigh,
        border = BorderStroke(1.dp, colors.glassBorderPurple.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = TejasSpacing.md, vertical = TejasSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.brandCyan,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun SelectableOptionChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    val colors = TejasTheme.colors
    Surface(
        onClick = onClick,
        modifier = Modifier.defaultMinSize(minHeight = 40.dp),
        shape = CircleShape,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CalendarDatePickerDialog(
    initialDate: LocalDate,
    onDateSelected: (LocalDate) -> Unit,
    onDismiss: () -> Unit
) {
    val initialMillis = remember(initialDate) {
        initialDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val pickedMillis = datePickerState.selectedDateMillis
                    if (pickedMillis != null) {
                        val pickedDate = Instant.ofEpochMilli(pickedMillis)
                            .atZone(ZoneOffset.UTC)
                            .toLocalDate()
                        onDateSelected(pickedDate)
                    } else {
                        onDismiss()
                    }
                }
            ) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    ) {
        DatePicker(state = datePickerState)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CalendarTimePickerDialog(
    initialTime: LocalTime,
    onTimeSelected: (LocalTime) -> Unit,
    onDismiss: () -> Unit
) {
    val timePickerState = rememberTimePickerState(
        initialHour = initialTime.hour,
        initialMinute = initialTime.minute
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    onTimeSelected(LocalTime.of(timePickerState.hour, timePickerState.minute))
                }
            ) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
        text = {
            TimePicker(state = timePickerState)
        }
    )
}

fun CalendarEventCategory.displayName(): String = when (this) {
    CalendarEventCategory.PERSONAL -> "Personal"
    CalendarEventCategory.WORK -> "Work"
    CalendarEventCategory.MEETING -> "Meeting"
    CalendarEventCategory.OTHER -> "Other"
}

