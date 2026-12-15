package com.prem.tejas.ui.screens.home

import com.prem.tejas.domain.model.AdvancedNetworkInfo
import com.prem.tejas.domain.model.AppMemoryInfo
import com.prem.tejas.domain.model.AppStorageInfo
import com.prem.tejas.domain.model.BatteryChargingStatus
import com.prem.tejas.domain.model.BatteryHealthStatus
import com.prem.tejas.domain.model.BatteryPowerSource
import com.prem.tejas.domain.model.BatterySnapshot
import com.prem.tejas.domain.model.CalendarEvent
import com.prem.tejas.domain.model.DashboardModuleData
import com.prem.tejas.domain.model.Goal
import com.prem.tejas.domain.model.GoalMilestone
import com.prem.tejas.domain.model.GoalProgressMode
import com.prem.tejas.domain.model.GoalStatus
import com.prem.tejas.domain.model.GoalWithMilestones
import com.prem.tejas.domain.model.Habit
import com.prem.tejas.domain.model.HabitCompletion
import com.prem.tejas.domain.model.HabitSchedule
import com.prem.tejas.domain.model.HabitScheduleType
import com.prem.tejas.domain.model.InternalStorageInfo
import com.prem.tejas.domain.model.MemoryPressureLevel
import com.prem.tejas.domain.model.MemorySnapshot
import com.prem.tejas.domain.model.MobileNetworkInfo
import com.prem.tejas.domain.model.NetworkConnectionType
import com.prem.tejas.domain.model.NetworkGeneration
import com.prem.tejas.domain.model.NetworkOverview
import com.prem.tejas.domain.model.NetworkQualityInfo
import com.prem.tejas.domain.model.NetworkSnapshot
import com.prem.tejas.domain.model.Reminder
import com.prem.tejas.domain.model.StorageHealthStatus
import com.prem.tejas.domain.model.StorageSnapshot
import com.prem.tejas.domain.model.SystemMemoryInfo
import com.prem.tejas.domain.model.Task
import com.prem.tejas.domain.model.WifiNetworkInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

class HomeSummaryCalculatorTest {

    private val utc = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 12, 12)

    @Test
    fun `battery storage memory and network map live values and unavailable states`() {
        val battery = HomeSummaryCalculator.mapBattery(
            DashboardModuleData.Available(
                BatterySnapshot(
                    percentage = 78,
                    level = 78,
                    scale = 100,
                    isPresent = true,
                    chargingStatus = BatteryChargingStatus.CHARGING,
                    powerSource = BatteryPowerSource.AC,
                    isCharging = true,
                    healthStatus = BatteryHealthStatus.GOOD,
                    temperatureCelsius = 35.0f,
                    voltageVolts = 4.2f,
                    technology = "Li-poly",
                    chargeCounterMicroAh = null,
                    currentNowMicroA = null,
                    currentAverageMicroA = null,
                    energyCounterNwh = null,
                    capacityPercent = 78,
                    chargeTimeRemainingMillis = null,
                    refreshedAtMillis = 1_000L
                )
            )
        ) as DashboardModuleData.Available
        assertEquals("78%", battery.data.percentageText)
        assertEquals("Charging · AC", battery.data.statusText)
        assertTrue(battery.data.isCharging)
        assertEquals(0.78f, battery.data.progress, 0.001f)

        val storage = HomeSummaryCalculator.mapStorage(
            DashboardModuleData.Available(
                StorageSnapshot(
                    internal = InternalStorageInfo(
                        totalBytes = 100L * 1024L * 1024L * 1024L,
                        availableBytes = 25L * 1024L * 1024L * 1024L,
                        freeBytes = 25L * 1024L * 1024L * 1024L,
                        usedBytes = 75L * 1024L * 1024L * 1024L,
                        usagePercent = 75,
                        blockSizeBytes = 4096L,
                        totalBlocks = 1000L,
                        availableBlocks = 250L,
                        healthStatus = StorageHealthStatus.LOW
                    ),
                    volumes = emptyList(),
                    categories = emptyList(),
                    appStorage = AppStorageInfo(null, null, null, null, null, null),
                    recommendations = emptyList(),
                    refreshedAtMillis = 1_000L
                )
            )
        ) as DashboardModuleData.Available
        assertEquals("75% used", storage.data.usagePercentText)
        assertEquals("75.00 GB / 100.00 GB", storage.data.usedOverTotalText)
        assertEquals("25.00 GB free", storage.data.availableText)

        val memory = HomeSummaryCalculator.mapMemory(
            DashboardModuleData.Available(
                MemorySnapshot(
                    system = SystemMemoryInfo(
                        totalBytes = 12L * 1024L * 1024L * 1024L,
                        availableBytes = 6L * 1024L * 1024L * 1024L,
                        usedBytes = 6L * 1024L * 1024L * 1024L,
                        usagePercent = 50,
                        thresholdBytes = null,
                        isLowMemory = false,
                        pressureLevel = MemoryPressureLevel.NORMAL
                    ),
                    app = AppMemoryInfo(null, null, null, null, null, null, null, null, null, null),
                    refreshedAtMillis = 1_000L
                )
            )
        ) as DashboardModuleData.Available
        assertEquals("50% used", memory.data.usagePercentText)
        assertEquals("6.00 GB / 12.00 GB", memory.data.usedOverTotalText)

        val network = HomeSummaryCalculator.mapNetwork(
            DashboardModuleData.Available(
                NetworkSnapshot(
                    overview = NetworkOverview(
                        isConnected = true,
                        connectionType = NetworkConnectionType.CELLULAR,
                        hasInternetCapability = true,
                        isInternetValidated = true,
                        isMetered = true,
                        isNotRestricted = true,
                        isCaptivePortal = false,
                        isSuspended = false,
                        isVpnActive = false,
                        transports = listOf("CELLULAR")
                    ),
                    wifi = WifiNetworkInfo(false, false, null, null, null, null, null),
                    mobile = MobileNetworkInfo(true, true, NetworkGeneration.GEN_5G, false, null),
                    quality = NetworkQualityInfo(null, null, emptyList()),
                    advanced = AdvancedNetworkInfo(null, emptyList(), emptyList(), null, null, null),
                    refreshedAtMillis = 1_000L
                )
            )
        ) as DashboardModuleData.Available
        assertEquals("Connected", network.data.statusText)
        assertEquals("Mobile · 5G · Online", network.data.detailText)

        assertEquals(DashboardModuleData.Loading, HomeSummaryCalculator.mapBattery(DashboardModuleData.Loading))
        assertTrue(HomeSummaryCalculator.mapStorage(DashboardModuleData.Unavailable("Err")) is DashboardModuleData.Unavailable)
    }

    @Test
    fun `today tasks only count tasks due today in local zone`() {
        val todayNoon = ZonedDateTime.of(2026, 12, 12, 12, 0, 0, 0, utc).toInstant().toEpochMilli()
        val tomorrowNoon = ZonedDateTime.of(2026, 12, 13, 12, 0, 0, 0, utc).toInstant().toEpochMilli()

        val summary = HomeSummaryCalculator.calculateTodayTasks(
            tasks = listOf(
                Task(id = 1L, title = "Done Today", isCompleted = true, dueAtMillis = todayNoon, createdAtMillis = 1L, updatedAtMillis = 2L),
                Task(id = 2L, title = "Pending Today", isCompleted = false, dueAtMillis = todayNoon, createdAtMillis = 1L, updatedAtMillis = 2L),
                Task(id = 3L, title = "Tomorrow Pending", isCompleted = false, dueAtMillis = tomorrowNoon, createdAtMillis = 1L, updatedAtMillis = 2L),
                Task(id = 4L, title = "Undated Pending", isCompleted = false, dueAtMillis = null, createdAtMillis = 1L, updatedAtMillis = 2L)
            ),
            today = today,
            zoneId = utc
        )

        assertEquals(2, summary.dueTodayTotal)
        assertEquals(1, summary.dueTodayCompleted)
        assertEquals(1, summary.dueTodayRemaining)
        assertEquals(3, summary.pendingBacklogCount)
    }

    @Test
    fun `today reminders calculate today completed and pending accurately`() {
        val todayMorning = ZonedDateTime.of(2026, 12, 12, 9, 0, 0, 0, utc).toInstant().toEpochMilli()
        val yesterdayMorning = ZonedDateTime.of(2026, 12, 11, 9, 0, 0, 0, utc).toInstant().toEpochMilli()

        val summary = HomeSummaryCalculator.calculateTodayReminders(
            reminders = listOf(
                Reminder(id = 1L, title = "Today Pending", triggerAtMillis = todayMorning, isCompleted = false, createdAtMillis = 1L),
                Reminder(id = 2L, title = "Today Done", triggerAtMillis = todayMorning, isCompleted = true, createdAtMillis = 1L),
                Reminder(id = 3L, title = "Past Pending", triggerAtMillis = yesterdayMorning, isCompleted = false, createdAtMillis = 1L)
            ),
            today = today,
            zoneId = utc
        )

        assertEquals(2, summary.scheduledTodayTotal)
        assertEquals(1, summary.scheduledTodayCompleted)
        assertEquals(1, summary.scheduledTodayPending)
        assertEquals(2, summary.totalPendingCount)
    }

    @Test
    fun `habits progress counts only active scheduled today habits`() {
        val todayDay = today.toEpochDay()
        // 2026-12-12 is Saturday. Schedule weekly Monday-only habit as rest day!
        val mondayOnly = HabitSchedule(
            scheduleType = HabitScheduleType.WEEKLY,
            weekdayMask = HabitSchedule.bitFor(java.time.DayOfWeek.MONDAY),
            dailyTarget = 1
        )

        val summary = HomeSummaryCalculator.calculateTodayHabits(
            activeHabits = listOf(
                Habit(id = 1L, title = "Daily Read", schedule = HabitSchedule(), isArchived = false, createdAtMillis = 1L, updatedAtMillis = 1L),
                Habit(id = 2L, title = "Daily Walk", schedule = HabitSchedule(), isArchived = false, createdAtMillis = 1L, updatedAtMillis = 1L),
                Habit(id = 3L, title = "Monday Rest", schedule = mondayOnly, isArchived = false, createdAtMillis = 1L, updatedAtMillis = 1L),
                Habit(id = 4L, title = "Archived Habit", schedule = HabitSchedule(), isArchived = true, createdAtMillis = 1L, updatedAtMillis = 1L)
            ),
            completions = listOf(
                HabitCompletion(id = 10L, habitId = 1L, epochDay = todayDay, completedCount = 1, targetCountSnapshot = 1, completedAtMillis = 100L)
            ),
            scheduleHistory = emptyList(),
            today = today,
            zoneId = utc
        )

        assertEquals(2, summary.scheduledTodayCount)
        assertEquals(1, summary.completedTodayCount)
        assertEquals(1, summary.remainingTodayCount)
    }

    @Test
    fun `goals progress averages active goals without mixing with daily counts`() {
        val todayDay = today.toEpochDay()
        val g1 = GoalWithMilestones(
            goal = Goal(
                id = 1L,
                title = "Learn Rust",
                status = GoalStatus.ACTIVE,
                progressMode = GoalProgressMode.MILESTONE,
                startEpochDay = todayDay,
                createdAtMillis = 1L,
                updatedAtMillis = 1L
            ),
            milestones = listOf(
                GoalMilestone(id = 1L, goalId = 1L, title = "Ch1", isCompleted = true),
                GoalMilestone(id = 2L, goalId = 1L, title = "Ch2", isCompleted = false)
            )
        )
        val g2 = GoalWithMilestones(
            goal = Goal(
                id = 2L,
                title = "Save Fund",
                status = GoalStatus.ACTIVE,
                progressMode = GoalProgressMode.MANUAL,
                manualProgress = 100,
                startEpochDay = todayDay,
                createdAtMillis = 1L,
                updatedAtMillis = 1L
            ),
            milestones = emptyList()
        )
        val pausedGoal = GoalWithMilestones(
            goal = Goal(id = 3L, title = "Paused", status = GoalStatus.PAUSED, progressMode = GoalProgressMode.MANUAL, manualProgress = 10, startEpochDay = todayDay, createdAtMillis = 1L, updatedAtMillis = 1L),
            milestones = emptyList()
        )
        val doneGoal = GoalWithMilestones(
            goal = Goal(id = 4L, title = "Done", status = GoalStatus.COMPLETED, startEpochDay = todayDay, createdAtMillis = 1L, updatedAtMillis = 1L),
            milestones = emptyList()
        )

        val summary = HomeSummaryCalculator.calculateGoalsSummary(
            goalsWithMilestones = listOf(g1, g2, pausedGoal, doneGoal),
            todayEpochDay = todayDay
        )

        assertEquals(2, summary.activeGoalsCount)
        assertEquals(1, summary.completedGoalsCount)
        assertEquals(75, summary.averageProgressPercent)
        assertEquals("Learn Rust", summary.featuredGoalTitle)
        assertEquals(50, summary.featuredGoalProgressPercent)
    }

    @Test
    fun `calendar events map today all-day and timed items cleanly`() {
        val start10Am = ZonedDateTime.of(2026, 12, 12, 10, 30, 0, 0, utc).toInstant().toEpochMilli()
        val end11Am = ZonedDateTime.of(2026, 12, 12, 11, 30, 0, 0, utc).toInstant().toEpochMilli()
        val dayStart = today.atStartOfDay(utc).toInstant().toEpochMilli()

        val summary = HomeSummaryCalculator.mapTodayCalendarEvents(
            events = listOf(
                CalendarEvent(id = 1L, title = "Standup", startTimeMillis = start10Am, endTimeMillis = end11Am, isAllDay = false, createdAtMillis = 1L, updatedAtMillis = 1L),
                CalendarEvent(id = 2L, title = "Conference Day", startTimeMillis = dayStart, endTimeMillis = dayStart + 3600_000L, isAllDay = true, createdAtMillis = 1L, updatedAtMillis = 1L),
                CalendarEvent(id = 3L, title = "Design Sync", startTimeMillis = start10Am + 3600_000L, endTimeMillis = end11Am + 3600_000L, isAllDay = false, createdAtMillis = 1L, updatedAtMillis = 1L),
                CalendarEvent(id = 4L, title = "Late Review", startTimeMillis = start10Am + 7200_000L, endTimeMillis = end11Am + 7200_000L, isAllDay = false, createdAtMillis = 1L, updatedAtMillis = 1L)
            ),
            today = today,
            zoneId = utc,
            locale = Locale.US
        )

        assertEquals(4, summary.totalTodayCount)
        assertEquals(3, summary.events.size)
        assertEquals("All day", summary.events[0].timeLabel)
        assertEquals("Conference Day", summary.events[0].title)
        assertFalse(summary.events[1].isAllDay)
    }

    @Test
    fun `dashboard destination routes match exact navigation titles`() {
        assertEquals("Battery", HomeDashboardDestination.BATTERY.routeTitle)
        assertEquals("Storage", HomeDashboardDestination.STORAGE.routeTitle)
        assertEquals("Device Memory", HomeDashboardDestination.MEMORY.routeTitle)
        assertEquals("Network", HomeDashboardDestination.NETWORK.routeTitle)
        assertEquals("Device Status", HomeDashboardDestination.DEVICE_STATUS.routeTitle)
        assertEquals("Tasks", HomeDashboardDestination.TASKS.routeTitle)
        assertEquals("Reminders", HomeDashboardDestination.REMINDERS.routeTitle)
        assertEquals("Habits", HomeDashboardDestination.HABITS.routeTitle)
        assertEquals("Goals", HomeDashboardDestination.GOALS.routeTitle)
        assertEquals("Calendar", HomeDashboardDestination.CALENDAR.routeTitle)
        assertNull(HomeTodaySummary(isLoading = false).errorMessage)
    }
}

