package com.prem.tejas.ui.screens.explore

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector

@Immutable
data class ExploreModuleItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val usePurpleAccent: Boolean = false,
    val opensAssistantTab: Boolean = false
)

@Immutable
data class ExploreCategory(
    val id: String,
    val title: String,
    val modules: List<ExploreModuleItem>
)

object ExploreSampleData {
    val categories: List<ExploreCategory> = listOf(
        ExploreCategory(
            id = "personal_intelligence",
            title = "Personal Intelligence",
            modules = listOf(
                ExploreModuleItem("ai_assistant", "AI Assistant", "Demo workspace", Icons.Rounded.AutoAwesome, false, opensAssistantTab = true),
                ExploreModuleItem("memory", "Memory", "Coming soon", Icons.Rounded.Psychology, true),
                ExploreModuleItem("knowledge_search", "Knowledge Search", "Search notes, docs & OCR", Icons.Rounded.Search, false)
            )
        ),
        ExploreCategory(
            id = "life_management",
            title = "Life Management",
            modules = listOf(
                ExploreModuleItem("tasks", "Tasks", "Manage tasks & priorities", Icons.Rounded.CheckCircleOutline, true),
                ExploreModuleItem("reminders", "Reminders", "Alerts & reminders", Icons.Rounded.NotificationsActive, false),
                ExploreModuleItem("calendar", "Calendar", "Events & schedule", Icons.Rounded.CalendarMonth, true),
                ExploreModuleItem("habits", "Habits", "Daily streaks & tracking", Icons.Rounded.Repeat, false),
                ExploreModuleItem("goals", "Goals", "Milestones & progress", Icons.Rounded.Flag, true)
            )
        ),
        ExploreCategory(
            id = "device_intelligence",
            title = "Device Intelligence",
            modules = listOf(
                ExploreModuleItem("device_dashboard", "Device Dashboard", "Unified health & live monitoring", Icons.Rounded.MonitorHeart, true),
                ExploreModuleItem("battery", "Battery", "Live health & power metrics", Icons.Rounded.BatteryChargingFull, false),
                ExploreModuleItem("storage", "Storage", "Filesystem & app usage", Icons.Rounded.SdStorage, true),
                ExploreModuleItem("device_memory", "Memory", "System RAM & app memory", Icons.Rounded.Memory, false),
                ExploreModuleItem("network", "Network", "Connectivity & bandwidth", Icons.Rounded.Wifi, true),
                ExploreModuleItem("hardware", "Hardware & System", "Device, CPU, GPU & sensors", Icons.Rounded.DeveloperBoard, false)
            )
        ),
        ExploreCategory(
            id = "personal_knowledge",
            title = "Personal Knowledge",
            modules = listOf(
                ExploreModuleItem("notes", "Notes", "Offline notes, tags & search", Icons.Rounded.EditNote, false),
                ExploreModuleItem("documents", "Documents", "Import, organize & manage files", Icons.Rounded.Description, true),
                ExploreModuleItem("ocr", "OCR", "Scan & extract PDF text offline", Icons.Rounded.DocumentScanner, false),
                ExploreModuleItem("saved_links", "Saved Links", "Coming soon", Icons.Rounded.BookmarkBorder, true)
            )
        ),
        ExploreCategory(
            id = "personal_management",
            title = "Personal Management",
            modules = listOf(
                ExploreModuleItem("finance", "Finance", "Coming soon", Icons.Rounded.AccountBalanceWallet, false),
                ExploreModuleItem("personal_vault", "Personal Vault", "Coming soon", Icons.Rounded.Lock, true)
            )
        ),
        ExploreCategory(
            id = "automation",
            title = "Automation",
            modules = listOf(
                ExploreModuleItem("automation_rules", "Automation Rules", "Coming soon", Icons.Rounded.Bolt, true),
                ExploreModuleItem("scheduled_actions", "Scheduled Actions", "Coming soon", Icons.Rounded.Schedule, false)
            )
        )
    )
}

