package com.prem.tejas.ui.screens.timeline

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector

@Immutable
data class TimelineEvent(
    val id: String,
    val title: String,
    val description: String,
    val time: String,
    val icon: ImageVector,
    val usePurpleAccent: Boolean = false
)

@Immutable
data class TimelineDateGroup(
    val id: String,
    val dateLabel: String,
    val events: List<TimelineEvent>
)

/**
 * Sample activity data for Task 1.6B Timeline preview.
 */
object TimelineSampleData {
    val groups: List<TimelineDateGroup> = listOf(
        TimelineDateGroup(
            id = "today",
            dateLabel = "Today",
            events = listOf(
                TimelineEvent(
                    id = "t1",
                    title = "TEJAS Command Centre Initialized",
                    description = "Spatial Purple Edition interface loaded (Sample event).",
                    time = "11:20 AM",
                    icon = Icons.Rounded.AutoAwesome,
                    usePurpleAccent = false
                ),
                TimelineEvent(
                    id = "t2",
                    title = "Task Reminder Queued",
                    description = "Review Personal Intelligence System milestones (Sample event).",
                    time = "09:45 AM",
                    icon = Icons.Rounded.CheckCircleOutline,
                    usePurpleAccent = true
                ),
                TimelineEvent(
                    id = "t3",
                    title = "Morning Brief Prepared",
                    description = "3 pending tasks and 2 reminders summarized (Sample event).",
                    time = "08:00 AM",
                    icon = Icons.Rounded.NotificationsActive,
                    usePurpleAccent = false
                )
            )
        ),
        TimelineDateGroup(
            id = "yesterday",
            dateLabel = "Yesterday",
            events = listOf(
                TimelineEvent(
                    id = "y1",
                    title = "Note Captured",
                    description = "Architecture notes for Clean Architecture + MVVM (Sample event).",
                    time = "07:15 PM",
                    icon = Icons.Rounded.EditNote,
                    usePurpleAccent = true
                ),
                TimelineEvent(
                    id = "y2",
                    title = "Device Check Completed",
                    description = "Storage & battery snapshot recorded (Sample event).",
                    time = "02:30 PM",
                    icon = Icons.Rounded.Devices,
                    usePurpleAccent = false
                ),
                TimelineEvent(
                    id = "y3",
                    title = "Automation Rule Previewed",
                    description = "Evening focus mode trigger drafted (Sample event).",
                    time = "11:10 AM",
                    icon = Icons.Rounded.Bolt,
                    usePurpleAccent = true
                )
            )
        )
    )
}

