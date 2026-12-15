package com.prem.tejas.ui.screens.home

import androidx.compose.runtime.Immutable
import com.prem.tejas.domain.model.DashboardModuleData
import java.time.LocalDate

@Immutable
data class HomeDeviceSummary(
    val battery: DashboardModuleData<HomeBatteryCardData> = DashboardModuleData.Loading,
    val storage: DashboardModuleData<HomeUsageCardData> = DashboardModuleData.Loading,
    val memory: DashboardModuleData<HomeUsageCardData> = DashboardModuleData.Loading,
    val network: DashboardModuleData<HomeNetworkCardData> = DashboardModuleData.Loading
)

@Immutable
data class HomeBatteryCardData(
    val percentageText: String,
    val statusText: String,
    val progress: Float,
    val isCharging: Boolean
)

@Immutable
data class HomeUsageCardData(
    val usagePercentText: String,
    val usedOverTotalText: String,
    val availableText: String,
    val progress: Float
)

@Immutable
data class HomeNetworkCardData(
    val isConnected: Boolean,
    val statusText: String,
    val detailText: String
)

@Immutable
data class HomeTasksSummary(
    val dueTodayTotal: Int = 0,
    val dueTodayCompleted: Int = 0,
    val dueTodayRemaining: Int = 0,
    val pendingBacklogCount: Int = 0
)

@Immutable
data class HomeRemindersSummary(
    val scheduledTodayTotal: Int = 0,
    val scheduledTodayCompleted: Int = 0,
    val scheduledTodayPending: Int = 0,
    val totalPendingCount: Int = 0
)

@Immutable
data class HomeHabitsSummary(
    val scheduledTodayCount: Int = 0,
    val completedTodayCount: Int = 0,
    val remainingTodayCount: Int = 0
)

@Immutable
data class HomeGoalsSummary(
    val activeGoalsCount: Int = 0,
    val completedGoalsCount: Int = 0,
    val averageProgressPercent: Int = 0,
    val featuredGoalTitle: String? = null,
    val featuredGoalProgressPercent: Int = 0
)

@Immutable
data class HomeCalendarEventPreview(
    val id: Long,
    val title: String,
    val timeLabel: String,
    val isAllDay: Boolean
)

@Immutable
data class HomeCalendarSummary(
    val totalTodayCount: Int = 0,
    val events: List<HomeCalendarEventPreview> = emptyList()
)

@Immutable
data class HomeTodaySummary(
    val date: LocalDate = LocalDate.now(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val tasks: HomeTasksSummary = HomeTasksSummary(),
    val reminders: HomeRemindersSummary = HomeRemindersSummary(),
    val habits: HomeHabitsSummary = HomeHabitsSummary(),
    val goals: HomeGoalsSummary = HomeGoalsSummary(),
    val calendar: HomeCalendarSummary = HomeCalendarSummary()
) {
    val totalDailyItems: Int
        get() = tasks.dueTodayTotal + habits.scheduledTodayCount

    val completedDailyItems: Int
        get() = tasks.dueTodayCompleted + habits.completedTodayCount

    val dailyCompletionFraction: Float
        get() = if (totalDailyItems > 0) {
            (completedDailyItems.toFloat() / totalDailyItems.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

@Immutable
data class HomeUiState(
    val today: HomeTodaySummary = HomeTodaySummary(),
    val device: HomeDeviceSummary = HomeDeviceSummary(),
    val allowAssistantSuggestions: Boolean = true
)

enum class HomeDashboardDestination(val routeTitle: String) {
    BATTERY("Battery"),
    STORAGE("Storage"),
    MEMORY("Device Memory"),
    NETWORK("Network"),
    DEVICE_STATUS("Device Status"),
    TASKS("Tasks"),
    REMINDERS("Reminders"),
    HABITS("Habits"),
    GOALS("Goals"),
    CALENDAR("Calendar")
}
