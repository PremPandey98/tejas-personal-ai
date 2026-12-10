package com.prem.tejas.ui.screens.home

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector

@Immutable
data class QuickActionItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val usePurpleAccent: Boolean = false,
    val opensExploreTab: Boolean = false
)

@Immutable
data class OverviewMetric(
    val id: String,
    val count: String,
    val label: String,
    val targetModule: String,
    val icon: ImageVector,
    val usePurpleAccent: Boolean = false
)

@Immutable
data class DeviceStatusMetric(
    val id: String,
    val label: String,
    val value: String,
    val progress: Float,
    val icon: ImageVector
)

/**
 * Static sample data for Task 1.6A Home UI preview.
 * Real data sources (Room, DataStore, device sensors) will be wired in later tasks.
 */
object HomeSampleData {
    val quickActions: List<QuickActionItem> = listOf(
        QuickActionItem(id = "notes", label = "Notes", icon = Icons.Rounded.EditNote, usePurpleAccent = false),
        QuickActionItem(id = "tasks", label = "Tasks", icon = Icons.Rounded.CheckCircleOutline, usePurpleAccent = true),
        QuickActionItem(id = "calendar", label = "Calendar", icon = Icons.Rounded.CalendarMonth, usePurpleAccent = true),
        QuickActionItem(id = "finance", label = "Finance", icon = Icons.Rounded.AccountBalanceWallet, usePurpleAccent = false),
        QuickActionItem(id = "documents", label = "Documents", icon = Icons.Rounded.Description, usePurpleAccent = false),
        QuickActionItem(id = "device_status", label = "Device Status", icon = Icons.Rounded.Devices, usePurpleAccent = true),
        QuickActionItem(id = "automation", label = "Automation", icon = Icons.Rounded.Bolt, usePurpleAccent = true),
        QuickActionItem(id = "explore", label = "Explore", icon = Icons.Rounded.Explore, usePurpleAccent = false, opensExploreTab = true)
    )

    val todayOverview: List<OverviewMetric> = listOf(
        OverviewMetric(
            id = "pending_tasks",
            count = "3",
            label = "Pending tasks",
            targetModule = "Tasks",
            icon = Icons.Rounded.TaskAlt,
            usePurpleAccent = false
        ),
        OverviewMetric(
            id = "upcoming_reminders",
            count = "2",
            label = "Upcoming reminders",
            targetModule = "Reminders",
            icon = Icons.Rounded.EventAvailable,
            usePurpleAccent = true
        )
    )

    val deviceStatusSample: List<DeviceStatusMetric> = listOf(
        DeviceStatusMetric(
            id = "battery",
            label = "Battery",
            value = "84%",
            progress = 0.84f,
            icon = Icons.Rounded.BatteryChargingFull
        ),
        DeviceStatusMetric(
            id = "storage",
            label = "Storage",
            value = "128 GB free",
            progress = 0.50f,
            icon = Icons.Rounded.SdStorage
        ),
        DeviceStatusMetric(
            id = "memory",
            label = "Memory",
            value = "5.8 GB free",
            progress = 0.52f,
            icon = Icons.Rounded.Memory
        )
    )
}
