package com.prem.tejas.ui.screens.tasks.components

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
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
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
import com.prem.tejas.domain.model.Task
import com.prem.tejas.domain.model.TaskPriority
import com.prem.tejas.ui.components.SpatialGlassCard
import com.prem.tejas.ui.theme.TejasShapeTokens
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TaskItemCard(
    task: Task,
    onToggleCompleted: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    val dueText = remember(task.dueAtMillis) {
        task.dueAtMillis?.let { formatDueDate(it) }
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
                    imageVector = if (task.isCompleted) {
                        Icons.Rounded.CheckCircle
                    } else {
                        Icons.Rounded.RadioButtonUnchecked
                    },
                    contentDescription = if (task.isCompleted) "Reopen task" else "Mark task completed",
                    tint = if (task.isCompleted) colors.success else MaterialTheme.colorScheme.primary
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(top = TejasSpacing.xs)
            ) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = if (task.isCompleted) {
                        colors.mutedLavender
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (task.description.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(TejasSpacing.xs))
                    Text(
                        text = task.description,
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
                    TaskPriorityBadge(priority = task.priority)
                    if (dueText != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarToday,
                                contentDescription = null,
                                tint = colors.mutedLavender,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(TejasSpacing.xs))
                            Text(
                                text = dueText,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.mutedLavender
                            )
                        }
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
                        contentDescription = "Edit task",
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
                        contentDescription = "Delete task",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TaskPriorityBadge(priority: TaskPriority) {
    val colors = TejasTheme.colors
    val (label, accent) = when (priority) {
        TaskPriority.HIGH -> "High" to MaterialTheme.colorScheme.error
        TaskPriority.MEDIUM -> "Medium" to colors.lavender
        TaskPriority.LOW -> "Low" to MaterialTheme.colorScheme.primary
    }

    Surface(
        shape = TejasShapeTokens.ChipShape,
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            modifier = Modifier.padding(horizontal = TejasSpacing.sm, vertical = 2.dp)
        )
    }
}

fun formatDueDate(epochMillis: Long): String {
    val date = Instant.ofEpochMilli(epochMillis)
        .atZone(ZoneId.systemDefault())
        .toLocalDate()
    return date.format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.getDefault()))
}

