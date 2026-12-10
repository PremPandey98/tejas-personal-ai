package com.prem.tejas.ui.screens.timeline

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.prem.tejas.ui.components.SpatialGlassCard
import com.prem.tejas.ui.components.TejasPrimaryButton
import com.prem.tejas.ui.components.TejasSectionHeader
import com.prem.tejas.ui.theme.TejasSpacing
import com.prem.tejas.ui.theme.TejasTheme

@Composable
fun TimelineScreen(
    modifier: Modifier = Modifier
) {
    val colors = TejasTheme.colors
    var showSampleData by rememberSaveable { mutableStateOf(true) }
    val groups = if (showSampleData) TimelineSampleData.groups else emptyList()

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = TejasSpacing.screenHorizontal)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = TejasSpacing.lg, bottom = TejasSpacing.sm),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Timeline",
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(TejasSpacing.xs))
                Text(
                    text = "Personal activity log (Sample data)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.mutedLavender
                )
            }
            Surface(
                shape = CircleShape,
                color = colors.darkPurple.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, colors.glassBorderPurple.copy(alpha = 0.5f))
            ) {
                IconButton(
                    onClick = { showSampleData = !showSampleData },
                    modifier = Modifier.defaultMinSize(
                        minWidth = TejasSpacing.minTouchTarget,
                        minHeight = TejasSpacing.minTouchTarget
                    )
                ) {
                    Icon(
                        imageVector = if (showSampleData) Icons.Rounded.LayersClear else Icons.Rounded.Restore,
                        contentDescription = if (showSampleData) "Preview empty state" else "Restore sample timeline",
                        tint = colors.brandCyan
                    )
                }
            }
        }

        if (groups.isEmpty()) {
            TimelineEmptyState(
                onRestoreSample = { showSampleData = true },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = TejasSpacing.md),
                verticalArrangement = Arrangement.spacedBy(TejasSpacing.lg)
            ) {
                groups.forEach { group ->
                    item(key = "header_${group.id}") {
                        TejasSectionHeader(title = group.dateLabel)
                    }
                    itemsIndexed(
                        items = group.events,
                        key = { _, event -> event.id }
                    ) { index, event ->
                        TimelineEventRow(
                            event = event,
                            isLastInGroup = index == group.events.lastIndex
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineEventRow(
    event: TimelineEvent,
    isLastInGroup: Boolean
) {
    val colors = TejasTheme.colors
    val nodeColor = if (event.usePurpleAccent) colors.lavender else colors.brandCyan

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
    ) {
        // Left timeline rail & dot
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
                        imageVector = event.icon,
                        contentDescription = null,
                        tint = nodeColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(TejasSpacing.sm))
                    Text(
                        text = event.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.width(TejasSpacing.sm))
                Text(
                    text = event.time,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.mutedLavender
                )
            }
            Spacer(modifier = Modifier.height(TejasSpacing.xs))
            Text(
                text = event.description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.mutedLavender
            )
        }
    }
}

@Composable
private fun TimelineEmptyState(
    onRestoreSample: () -> Unit,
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
                text = "No activity recorded yet",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(TejasSpacing.xs))
            Text(
                text = "Your interactions, reminders, and intelligence events will appear here.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.mutedLavender,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(TejasSpacing.lg))
            TejasPrimaryButton(
                text = "Load Sample Timeline",
                onClick = onRestoreSample,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
