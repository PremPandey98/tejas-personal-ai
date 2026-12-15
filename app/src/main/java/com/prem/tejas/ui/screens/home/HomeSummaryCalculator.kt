package com.prem.tejas.ui.screens.home

import com.prem.tejas.data.memory.MemoryMapper
import com.prem.tejas.data.storage.StorageMapper
import com.prem.tejas.domain.calculator.GoalProgressCalculator
import com.prem.tejas.domain.calculator.HabitStreakCalculator
import com.prem.tejas.domain.model.BatteryChargingStatus
import com.prem.tejas.domain.model.BatteryPowerSource
import com.prem.tejas.domain.model.BatterySnapshot
import com.prem.tejas.domain.model.CalendarEvent
import com.prem.tejas.domain.model.DashboardModuleData
import com.prem.tejas.domain.model.GoalStatus
import com.prem.tejas.domain.model.GoalWithMilestones
import com.prem.tejas.domain.model.Habit
import com.prem.tejas.domain.model.HabitCompletion
import com.prem.tejas.domain.model.HabitScheduleHistory
import com.prem.tejas.domain.model.MemorySnapshot
import com.prem.tejas.domain.model.NetworkConnectionType
import com.prem.tejas.domain.model.NetworkGeneration
import com.prem.tejas.domain.model.NetworkSnapshot
import com.prem.tejas.domain.model.Reminder
import com.prem.tejas.domain.model.StorageSnapshot
import com.prem.tejas.domain.model.Task
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Pure mapper computing live Home Dashboard cards from Phase 2 & Phase 3 domain models.
 */
object HomeSummaryCalculator {

    fun mapBattery(state: DashboardModuleData<BatterySnapshot>): DashboardModuleData<HomeBatteryCardData> =
        when (state) {
            DashboardModuleData.Loading -> DashboardModuleData.Loading
            is DashboardModuleData.Unavailable -> state
            is DashboardModuleData.Available -> {
                val snap = state.data
                val pct = snap.percentage?.coerceIn(0, 100)
                val pctText = pct?.let { "$it%" } ?: "Not available"
                val statusLabel = when (snap.chargingStatus) {
                    BatteryChargingStatus.CHARGING -> "Charging"
                    BatteryChargingStatus.DISCHARGING -> "Discharging"
                    BatteryChargingStatus.FULL -> "Full"
                    BatteryChargingStatus.NOT_CHARGING -> "Not charging"
                    BatteryChargingStatus.UNKNOWN -> "Unknown"
                }
                val sourceSuffix = when (snap.powerSource) {
                    BatteryPowerSource.AC -> " · AC"
                    BatteryPowerSource.USB -> " · USB"
                    BatteryPowerSource.WIRELESS -> " · Wireless"
                    BatteryPowerSource.DOCK -> " · Dock"
                    BatteryPowerSource.UNKNOWN -> ""
                }
                val detail = if (snap.isCharging) "$statusLabel$sourceSuffix" else statusLabel
                DashboardModuleData.Available(
                    HomeBatteryCardData(
                        percentageText = pctText,
                        statusText = detail,
                        progress = ((pct ?: 0) / 100f).coerceIn(0f, 1f),
                        isCharging = snap.isCharging
                    )
                )
            }
        }

    fun mapStorage(state: DashboardModuleData<StorageSnapshot>): DashboardModuleData<HomeUsageCardData> =
        when (state) {
            DashboardModuleData.Loading -> DashboardModuleData.Loading
            is DashboardModuleData.Unavailable -> state
            is DashboardModuleData.Available -> {
                val info = state.data.internal
                val total = info.totalBytes
                val used = info.usedBytes
                val avail = info.availableBytes
                val pct = info.usagePercent?.coerceIn(0, 100)
                    ?: if (total != null && total > 0L && used != null && used >= 0L) {
                        ((used * 100L) / total).toInt().coerceIn(0, 100)
                    } else {
                        null
                    }
                val usedText = StorageMapper.formatBytesReadable(used)
                val totalText = StorageMapper.formatBytesReadable(total)
                val availText = StorageMapper.formatBytesReadable(avail)
                DashboardModuleData.Available(
                    HomeUsageCardData(
                        usagePercentText = pct?.let { "$it% used" } ?: "Not available",
                        usedOverTotalText = if (used != null && total != null) "$usedText / $totalText" else "Not available",
                        availableText = if (avail != null) "$availText free" else "Available: Not available",
                        progress = ((pct ?: 0) / 100f).coerceIn(0f, 1f)
                    )
                )
            }
        }

    fun mapMemory(state: DashboardModuleData<MemorySnapshot>): DashboardModuleData<HomeUsageCardData> =
        when (state) {
            DashboardModuleData.Loading -> DashboardModuleData.Loading
            is DashboardModuleData.Unavailable -> state
            is DashboardModuleData.Available -> {
                val sys = state.data.system
                val total = sys.totalBytes
                val used = sys.usedBytes
                val avail = sys.availableBytes
                val pct = sys.usagePercent?.coerceIn(0, 100)
                    ?: if (total != null && total > 0L && used != null && used >= 0L) {
                        ((used * 100L) / total).toInt().coerceIn(0, 100)
                    } else {
                        null
                    }
                val usedText = MemoryMapper.formatBytesReadable(used)
                val totalText = MemoryMapper.formatBytesReadable(total)
                val availText = MemoryMapper.formatBytesReadable(avail)
                DashboardModuleData.Available(
                    HomeUsageCardData(
                        usagePercentText = pct?.let { "$it% used" } ?: "Not available",
                        usedOverTotalText = if (used != null && total != null) "$usedText / $totalText" else "Not available",
                        availableText = if (avail != null) "$availText free" else "Available: Not available",
                        progress = ((pct ?: 0) / 100f).coerceIn(0f, 1f)
                    )
                )
            }
        }

    fun mapNetwork(state: DashboardModuleData<NetworkSnapshot>): DashboardModuleData<HomeNetworkCardData> =
        when (state) {
            DashboardModuleData.Loading -> DashboardModuleData.Loading
            is DashboardModuleData.Unavailable -> state
            is DashboardModuleData.Available -> {
                val ov = state.data.overview
                val mobileGen = state.data.mobile.generation
                val typeLabel = when (ov.connectionType) {
                    NetworkConnectionType.WIFI -> "Wi-Fi"
                    NetworkConnectionType.CELLULAR -> when (mobileGen) {
                        NetworkGeneration.GEN_5G -> "Mobile · 5G"
                        NetworkGeneration.GEN_4G -> "Mobile · 4G"
                        NetworkGeneration.GEN_3G -> "Mobile · 3G"
                        NetworkGeneration.GEN_2G -> "Mobile · 2G"
                        NetworkGeneration.UNKNOWN -> "Mobile"
                    }
                    NetworkConnectionType.ETHERNET -> "Ethernet"
                    NetworkConnectionType.VPN -> "VPN"
                    NetworkConnectionType.OTHER -> "Connected"
                    NetworkConnectionType.NONE -> "Disconnected"
                }
                val statusText = if (ov.isConnected) "Connected" else "Disconnected"
                val detailText = when {
                    !ov.isConnected -> "No active connection"
                    ov.isInternetValidated -> "$typeLabel · Online"
                    ov.hasInternetCapability -> "$typeLabel · Unvalidated"
                    else -> typeLabel
                }
                DashboardModuleData.Available(
                    HomeNetworkCardData(
                        isConnected = ov.isConnected,
                        statusText = statusText,
                        detailText = detailText
                    )
                )
            }
        }

    fun calculateTodayTasks(
        tasks: List<Task>,
        today: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): HomeTasksSummary {
        val (dayStartMillis, dayEndMillis) = dayBoundsMillis(today, zoneId)
        val dueToday = tasks.filter { task ->
            val due = task.dueAtMillis
            due != null && due in dayStartMillis..dayEndMillis
        }
        val completedToday = dueToday.count { it.isCompleted }
        val totalToday = dueToday.size
        val pendingBacklog = tasks.count { !it.isCompleted }
        return HomeTasksSummary(
            dueTodayTotal = totalToday,
            dueTodayCompleted = completedToday,
            dueTodayRemaining = (totalToday - completedToday).coerceAtLeast(0),
            pendingBacklogCount = pendingBacklog
        )
    }

    fun calculateTodayReminders(
        reminders: List<Reminder>,
        today: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): HomeRemindersSummary {
        val (dayStartMillis, dayEndMillis) = dayBoundsMillis(today, zoneId)
        val todayReminders = reminders.filter { it.triggerAtMillis in dayStartMillis..dayEndMillis }
        val completedToday = todayReminders.count { it.isCompleted }
        val totalToday = todayReminders.size
        val totalPending = reminders.count { !it.isCompleted }
        return HomeRemindersSummary(
            scheduledTodayTotal = totalToday,
            scheduledTodayCompleted = completedToday,
            scheduledTodayPending = (totalToday - completedToday).coerceAtLeast(0),
            totalPendingCount = totalPending
        )
    }

    fun calculateTodayHabits(
        activeHabits: List<Habit>,
        completions: List<HabitCompletion>,
        scheduleHistory: List<HabitScheduleHistory>,
        today: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): HomeHabitsSummary {
        val visibleHabits = activeHabits.filter { !it.isArchived }
        if (visibleHabits.isEmpty()) return HomeHabitsSummary()

        val completionsByHabit = completions.groupBy { it.habitId }
        val historyByHabit = scheduleHistory.groupBy { it.habitId }

        val todayStats = visibleHabits.map { habit ->
            HabitStreakCalculator.calculateStats(
                habit = habit,
                completions = completionsByHabit[habit.id].orEmpty(),
                scheduleHistory = historyByHabit[habit.id].orEmpty(),
                today = today,
                zoneId = zoneId
            )
        }.filter { it.isScheduledToday }

        val scheduledCount = todayStats.size
        val completedCount = todayStats.count { it.isCompletedToday }
        return HomeHabitsSummary(
            scheduledTodayCount = scheduledCount,
            completedTodayCount = completedCount,
            remainingTodayCount = (scheduledCount - completedCount).coerceAtLeast(0)
        )
    }

    fun calculateGoalsSummary(
        goalsWithMilestones: List<GoalWithMilestones>,
        todayEpochDay: Long
    ): HomeGoalsSummary {
        if (goalsWithMilestones.isEmpty()) return HomeGoalsSummary()

        val activeEntries = goalsWithMilestones.filter { it.goal.status == GoalStatus.ACTIVE }
        val completedCount = goalsWithMilestones.count { it.goal.status == GoalStatus.COMPLETED }

        if (activeEntries.isEmpty()) {
            return HomeGoalsSummary(
                activeGoalsCount = 0,
                completedGoalsCount = completedCount,
                averageProgressPercent = 0
            )
        }

        val summaries = activeEntries.map { entry ->
            entry.goal to GoalProgressCalculator.calculateProgress(
                goal = entry.goal,
                milestones = entry.milestones,
                todayEpochDay = todayEpochDay
            )
        }
        val avgProgress = summaries.sumOf { it.second.progressPercent } / summaries.size
        val featured = summaries.first()

        return HomeGoalsSummary(
            activeGoalsCount = activeEntries.size,
            completedGoalsCount = completedCount,
            averageProgressPercent = avgProgress.coerceIn(0, 100),
            featuredGoalTitle = featured.first.title,
            featuredGoalProgressPercent = featured.second.progressPercent
        )
    }

    fun mapTodayCalendarEvents(
        events: List<CalendarEvent>,
        today: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault()
    ): HomeCalendarSummary {
        val (dayStartMillis, dayEndMillis) = dayBoundsMillis(today, zoneId)
        val todayEvents = events
            .filter { it.endTimeMillis >= dayStartMillis && it.startTimeMillis <= dayEndMillis }
            .sortedWith(
                compareByDescending<CalendarEvent> { it.isAllDay }
                    .thenBy { it.startTimeMillis }
                    .thenBy { it.id }
            )

        val timeFormatter = DateTimeFormatter.ofPattern("h:mm a", locale)
        val previews = todayEvents.take(3).map { event ->
            val timeLabel = if (event.isAllDay) {
                "All day"
            } else {
                val startsBeforeToday = event.startTimeMillis < dayStartMillis
                val endsAfterToday = event.endTimeMillis > dayEndMillis
                when {
                    startsBeforeToday && endsAfterToday -> "All day (multi-day)"
                    startsBeforeToday -> {
                        val endStr = Instant.ofEpochMilli(event.endTimeMillis)
                            .atZone(zoneId).toLocalTime().format(timeFormatter)
                        "Until $endStr"
                    }
                    endsAfterToday -> {
                        val startStr = Instant.ofEpochMilli(event.startTimeMillis)
                            .atZone(zoneId).toLocalTime().format(timeFormatter)
                        "From $startStr"
                    }
                    else -> {
                        Instant.ofEpochMilli(event.startTimeMillis)
                            .atZone(zoneId).toLocalTime().format(timeFormatter)
                    }
                }
            }
            HomeCalendarEventPreview(
                id = event.id,
                title = event.title,
                timeLabel = timeLabel,
                isAllDay = event.isAllDay
            )
        }

        return HomeCalendarSummary(
            totalTodayCount = todayEvents.size,
            events = previews
        )
    }

    fun dayBoundsMillis(
        date: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Pair<Long, Long> {
        val start = date.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val end = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
        return start to end
    }
}

