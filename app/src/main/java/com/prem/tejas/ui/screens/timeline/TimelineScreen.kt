package com.prem.tejas.ui.screens.timeline

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prem.tejas.domain.model.TimelineActivityEvent
import com.prem.tejas.domain.model.TimelineCategory
import com.prem.tejas.domain.model.TimelineNavigationTarget
import com.prem.tejas.ui.components.SpatialGlassCard
import com.prem.tejas.ui.components.TejasSectionHeader
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TIMELINE_FILTER_OPTIONS: List<Pair<TimelineCategory?, String>> = listOf(
    null to "All",
    TimelineCategory.NOTE to "Notes",
    TimelineCategory.DOCUMENT to "Documents",
    TimelineCategory.OCR to "OCR",
    TimelineCategory.TASK to "Tasks",
    TimelineCategory.REMINDER to "Reminders",
    TimelineCategory.HABIT to "Habits",
    TimelineCategory.GOAL to "Goals",
    TimelineCategory.CALENDAR to "Calendar"
)

@Composable
fun TimelineScreen(
    onNavigate: (TimelineNavigationTarget) -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: TimelineViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = TejasTheme.colors

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is TimelineUiEvent.Navigate -> onNavigate(event.target)
                is TimelineUiEvent.ShowMessage -> onShowMessage(event.message)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = TejasSpacing.screenHorizontal)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = TejasSpacing.lg, bottom = TejasSpacing.sm)
        ) {
            Text(
                text = "Timeline",
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(TejasSpacing.xs))
            Text(
                text = if (uiState.isLoading) {
                    "Loading personal activity..."
                } else {
                    "Personal activity log (${uiState.totalCount})"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.mutedLavender
            )
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(TejasSpacing.xs),
            contentPadding = PaddingValues(vertical = TejasSpacing.xs),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(TIMELINE_FILTER_OPTIONS, key = { it.second }) { (category, label) ->
                FilterChip(
                    selected = uiState.selectedCategory == category,
                    onClick = { viewModel.onCategorySelected(category) },
                    label = { Text(label) }
                )
            }
        }

        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = colors.brandCyan)
                }
            }

            uiState.sections.isEmpty() -> {
                TimelineEmptyState(
                    hasFilter = uiState.selectedCategory != null,
                    modifier = Modifier.fillMaxSize()
                )
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = TejasSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(TejasSpacing.md)
                ) {
                    uiState.sections.forEach { section ->
                        item(key = "header_${section.id}") {
                            TejasSectionHeader(title = section.label)
                        }
                        itemsIndexed(
                            items = section.events,
                            key = { _, event -> event.id }
                        ) { index, event ->
                            TimelineEventRow(
                                event = event,
                                groupLabel = section.label,
                                isLastInGroup = index == section.events.lastIndex,
                                onClick = if (event.navigationTarget != null) {
                                    { viewModel.onEventClicked(event) }
                                } else {
                                    null
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineEventRow(
    event: TimelineActivityEvent,
    groupLabel: String,
    isLastInGroup: Boolean,
    onClick: (() -> Unit)?
) {
    val colors = TejasTheme.colors
    val usePurpleAccent = event.category == TimelineCategory.NOTE ||
        event.category == TimelineCategory.TASK ||
        event.category == TimelineCategory.GOAL ||
        event.category == TimelineCategory.AUTOMATION
    val nodeColor = if (usePurpleAccent) colors.lavender else colors.brandCyan
    val formattedTime = remember(event.occurredAtMillis, groupLabel) {
        formatTimelineTimestamp(event.occurredAtMillis, groupLabel)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
    ) {
        Column(
            modifier = Modifier
                .width(24.dp)
                .fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(nodeColor)
            )
            if (!isLastInGroup) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .weight(1f)
                        .padding(top = 4.dp)
                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                )
            }
        }

        Spacer(modifier = Modifier.width(TejasSpacing.sm))

        SpatialGlassCard(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = TejasSpacing.xs),
            onClick = onClick,
            contentPadding = PaddingValues(TejasSpacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = iconForCategory(event.category),
                        contentDescription = null,
                        tint = nodeColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(TejasSpacing.sm))
                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(TejasSpacing.sm))
                Text(
                    text = formattedTime,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.mutedLavender
                )
            }
            Spacer(modifier = Modifier.height(TejasSpacing.xs))
            Text(
                text = event.description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.mutedLavender,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TimelineEmptyState(
    hasFilter: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors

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
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colors.purpleSurface.copy(alpha = 0.7f))
                    .align(Alignment.CenterHorizontally),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    tint = colors.brandCyan,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.height(TejasSpacing.md))
            Text(
                text = if (hasFilter) "No matching events" else "No activity recorded yet",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(TejasSpacing.xs))
            Text(
                text = if (hasFilter) {
                    "Try selecting another category filter above."
                } else {
                    "Your notes, documents, OCR extractions, and Life Manager events will appear here."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.mutedLavender,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

private fun iconForCategory(category: TimelineCategory): ImageVector = when (category) {
    TimelineCategory.NOTE -> Icons.Rounded.EditNote
    TimelineCategory.DOCUMENT -> Icons.Rounded.Description
    TimelineCategory.OCR -> Icons.Rounded.DocumentScanner
    TimelineCategory.TASK -> Icons.Rounded.CheckCircleOutline
    TimelineCategory.REMINDER -> Icons.Rounded.NotificationsActive
    TimelineCategory.HABIT -> Icons.Rounded.Loop
    TimelineCategory.GOAL -> Icons.Rounded.Flag
    TimelineCategory.CALENDAR -> Icons.Rounded.CalendarMonth
    TimelineCategory.DEVICE -> Icons.Rounded.Devices
    TimelineCategory.AUTOMATION -> Icons.Rounded.Bolt
    TimelineCategory.ASSISTANT, TimelineCategory.SYSTEM -> Icons.Rounded.AutoAwesome
}

private fun formatTimelineTimestamp(millis: Long, groupLabel: String): String {
    val zone = ZoneId.systemDefault()
    val zoned = Instant.ofEpochMilli(millis).atZone(zone)
    val pattern = if (groupLabel == "Earlier") "d MMM, h:mm a" else "h:mm a"
    val formatter = DateTimeFormatter.ofPattern(pattern, Locale.getDefault())
    val today = LocalDate.now(zone)
    return if (zoned.toLocalDate() == today && groupLabel == "Today") {
        zoned.format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))
    } else {
        zoned.format(formatter)
    }
}
