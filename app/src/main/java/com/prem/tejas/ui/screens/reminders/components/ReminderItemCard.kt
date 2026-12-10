package com.prem.tejas.ui.screens.reminders.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prem.tejas.domain.model.Reminder
import com.prem.tejas.domain.model.ReminderRepeatRule
import com.prem.tejas.ui.components.SpatialGlassCard
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ReminderItemCard(
    reminder: Reminder,
    isOverdue: Boolean,
    onToggleCompleted: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    val formattedDateTime = remember(reminder.triggerAtMillis) {
        formatReminderDateTime(reminder.triggerAtMillis)
    }

    SpatialGlassCard(
        onClick = onEdit,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(TejasSpacing.md)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            IconButton(
                onClick = onToggleCompleted,
                modifier = Modifier.defaultMinSize(
                    minWidth = TejasSpacing.minTouchTarget,
                    minHeight = TejasSpacing.minTouchTarget
                )
            ) {
                Icon(
                    imageVector = if (reminder.isCompleted) {
                        Icons.Rounded.CheckCircle
                    } else {
                        Icons.Rounded.RadioButtonUnchecked
                    },
                    contentDescription = if (reminder.isCompleted) "Reopen reminder" else "Mark reminder completed",
                    tint = if (reminder.isCompleted) colors.success else MaterialTheme.colorScheme.primary
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(top = TejasSpacing.xs)
            ) {
                Text(
                    text = reminder.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        textDecoration = if (reminder.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = if (reminder.isCompleted) {
                        colors.mutedLavender
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (reminder.notes.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(TejasSpacing.xs))
                    Text(
                        text = reminder.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.mutedLavender,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(TejasSpacing.sm))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(TejasSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.AccessTime,
                            contentDescription = null,
                            tint = if (isOverdue) MaterialTheme.colorScheme.error else colors.mutedLavender,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(TejasSpacing.xs))
                        Text(
                            text = formattedDateTime,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isOverdue) MaterialTheme.colorScheme.error else colors.mutedLavender
                        )
                    }

                    if (isOverdue) {
                        ReminderBadge(label = "Overdue", accent = MaterialTheme.colorScheme.error)
                    }

                    if (reminder.repeatRule != ReminderRepeatRule.NONE) {
                        ReminderBadge(
                            label = reminder.repeatRule.displayLabel(),
                            accent = colors.lavender,
                            showRepeatIcon = true
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.defaultMinSize(
                        minWidth = 40.dp,
                        minHeight = TejasSpacing.minTouchTarget
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit reminder",
                        tint = colors.mutedLavender,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.defaultMinSize(
                        minWidth = 40.dp,
                        minHeight = TejasSpacing.minTouchTarget
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete reminder",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ReminderBadge(
    label: String,
    accent: androidx.compose.ui.graphics.Color,
    showRepeatIcon: Boolean = false
) {
    Surface(
        shape = TejasShapeTokens.ChipShape,
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = TejasSpacing.sm, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showRepeatIcon) {
                Icon(
                    imageVector = Icons.Rounded.Repeat,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(11.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = accent
            )
        }
    }
}

fun ReminderRepeatRule.displayLabel(): String = when (this) {
    ReminderRepeatRule.NONE -> "Once"
    ReminderRepeatRule.DAILY -> "Daily"
    ReminderRepeatRule.WEEKLY -> "Weekly"
    ReminderRepeatRule.MONTHLY -> "Monthly"
}

fun formatReminderDateTime(epochMillis: Long): String {
    val zdt = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault())
    return zdt.format(DateTimeFormatter.ofPattern("dd MMM, hh:mm a", Locale.getDefault()))
}

