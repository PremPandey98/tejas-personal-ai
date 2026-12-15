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
import com.prem.tejas.domain.model.GoalStatus
import com.prem.tejas.domain.model.GoalWithMilestones
import com.prem.tejas.domain.model.Habit
import com.prem.tejas.domain.model.HabitCompletion
import com.prem.tejas.domain.model.HabitDetails
import com.prem.tejas.domain.model.HabitSchedule
import com.prem.tejas.domain.model.HabitScheduleHistory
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
import com.prem.tejas.domain.model.ResolvedAssistantConfig
import com.prem.tejas.domain.model.StorageHealthStatus
import com.prem.tejas.domain.preferences.AppPreferencesProvider
import com.prem.tejas.domain.preferences.AssistantPreferencesResolver
import com.prem.tejas.domain.model.StorageSnapshot
import com.prem.tejas.domain.model.SystemMemoryInfo
import com.prem.tejas.domain.model.Task
import com.prem.tejas.domain.model.WifiNetworkInfo
import com.prem.tejas.domain.repository.BatteryRepository
import com.prem.tejas.domain.repository.CalendarRepository
import com.prem.tejas.domain.repository.GoalRepository
import com.prem.tejas.domain.repository.HabitRepository
import com.prem.tejas.domain.repository.MemoryRepository
import com.prem.tejas.domain.repository.NetworkRepository
import com.prem.tejas.domain.repository.ReminderRepository
import com.prem.tejas.domain.repository.StorageRepository
import com.prem.tejas.domain.repository.TaskRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state starts loading and emits empty overview with live device data`() = runTest(testDispatcher) {
        val viewModel = buildViewModel()
        assertTrue(viewModel.uiState.value.today.isLoading)
        assertEquals(DashboardModuleData.Loading, viewModel.uiState.value.device.battery)

        val collectJob = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.today.isLoading)
        assertEquals(0, state.today.tasks.dueTodayTotal)
        assertEquals(0, state.today.habits.scheduledTodayCount)
        assertEquals(0, state.today.calendar.totalTodayCount)
        assertEquals(
            "91%",
            (state.device.battery as DashboardModuleData.Available).data.percentageText
        )
        assertEquals(
            "Connected",
            (state.device.network as DashboardModuleData.Available).data.statusText
        )

        collectJob.cancel()
    }

    @Test
    fun `device storage failure reports Unavailable without crashing today overview`() = runTest(testDispatcher) {
        val failingStorage = object : StorageRepository {
            override suspend fun getStorageSnapshot(): StorageSnapshot {
                throw IllegalStateException("Storage probe failed")
            }
        }
        val viewModel = buildViewModel(storageRepository = failingStorage)
        val collectJob = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        val storage = viewModel.uiState.value.device.storage
        assertTrue(storage is DashboardModuleData.Unavailable)
        assertFalse(viewModel.uiState.value.today.isLoading)

        collectJob.cancel()
    }

    @Test
    fun `repository errors surface today errorMessage cleanly while remaining reactive`() = runTest(testDispatcher) {
        val failingTaskRepo = object : TaskRepository {
            override fun observeTasks(): Flow<List<Task>> = flow { throw RuntimeException("DB error") }
            override fun observePendingCount(): Flow<Int> = flowOf(0)
            override suspend fun getTaskById(id: Long): Task? = null
            override suspend fun upsertTask(task: Task): Long = 0L
            override suspend fun setTaskCompleted(id: Long, completed: Boolean, updatedAtMillis: Long) = Unit
            override suspend fun deleteTask(id: Long) = Unit
        }
        val viewModel = buildViewModel(taskRepository = failingTaskRepo)
        val collectJob = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        assertNotNull(viewModel.uiState.value.today.errorMessage)
        assertFalse(viewModel.uiState.value.today.isLoading)

        collectJob.cancel()
    }

    @Test
    fun `reactive updates propagate today task and goal counts`() = runTest(testDispatcher) {
        val today = LocalDate.now(ZoneId.systemDefault())
        val todayNoon = today.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val taskFlow = MutableStateFlow<List<Task>>(emptyList())
        val goalFlow = MutableStateFlow<List<GoalWithMilestones>>(emptyList())

        val viewModel = buildViewModel(
            taskRepository = object : TaskRepository {
                override fun observeTasks(): Flow<List<Task>> = taskFlow
                override fun observePendingCount(): Flow<Int> = flowOf(0)
                override suspend fun getTaskById(id: Long): Task? = null
                override suspend fun upsertTask(task: Task): Long = 0L
                override suspend fun setTaskCompleted(id: Long, completed: Boolean, updatedAtMillis: Long) = Unit
                override suspend fun deleteTask(id: Long) = Unit
            },
            goalRepository = object : GoalRepository {
                override fun observeGoals(): Flow<List<GoalWithMilestones>> = goalFlow
                override fun observeGoal(goalId: Long): Flow<GoalWithMilestones?> = flowOf(null)
                override suspend fun getGoalById(goalId: Long): GoalWithMilestones? = null
                override suspend fun createGoal(goal: Goal): Long = 0L
                override suspend fun updateGoal(goal: Goal) = Unit
                override suspend fun setGoalStatus(goalId: Long, status: GoalStatus, updatedAtMillis: Long) = Unit
                override suspend fun deleteGoal(goalId: Long) = Unit
                override suspend fun addMilestone(milestone: com.prem.tejas.domain.model.GoalMilestone): Long = 0L
                override suspend fun updateMilestone(milestone: com.prem.tejas.domain.model.GoalMilestone) = Unit
                override suspend fun reorderMilestones(goalId: Long, orderedMilestoneIds: List<Long>) = Unit
                override suspend fun setMilestoneCompleted(milestoneId: Long, isCompleted: Boolean, completedAtMillis: Long?) = Unit
                override suspend fun deleteMilestone(milestoneId: Long) = Unit
            }
        )
        val collectJob = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        taskFlow.value = listOf(
            Task(id = 1L, title = "Due Today", isCompleted = true, dueAtMillis = todayNoon, createdAtMillis = 1L, updatedAtMillis = 2L)
        )
        goalFlow.value = listOf(
            GoalWithMilestones(
                goal = Goal(
                    id = 1L,
                    title = "Ship TEJAS",
                    status = GoalStatus.ACTIVE,
                    progressMode = com.prem.tejas.domain.model.GoalProgressMode.MANUAL,
                    manualProgress = 80,
                    startEpochDay = today.toEpochDay(),
                    createdAtMillis = 1L,
                    updatedAtMillis = 1L
                ),
                milestones = emptyList()
            )
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(1, state.today.tasks.dueTodayTotal)
        assertEquals(1, state.today.tasks.dueTodayCompleted)
        assertEquals(80, state.today.goals.averageProgressPercent)

        collectJob.cancel()
    }

    private fun buildViewModel(
        storageRepository: StorageRepository = FakeStorageRepository(),
        taskRepository: TaskRepository = FakeTaskRepository(),
        goalRepository: GoalRepository = FakeGoalRepository()
    ): HomeViewModel = HomeViewModel(
        batteryRepository = FakeBatteryRepository(),
        storageRepository = storageRepository,
        memoryRepository = FakeMemoryRepository(),
        networkRepository = FakeNetworkRepository(),
        taskRepository = taskRepository,
        reminderRepository = FakeReminderRepository(),
        habitRepository = FakeHabitRepository(),
        goalRepository = goalRepository,
        calendarRepository = FakeCalendarRepository(),
        appPreferencesProvider = FakeAppPreferencesProvider(),
        ioDispatcher = testDispatcher
    )

    private class FakeBatteryRepository : BatteryRepository {
        private val snapshot = BatterySnapshot(
            percentage = 91, level = 91, scale = 100, isPresent = true,
            chargingStatus = BatteryChargingStatus.DISCHARGING,
            powerSource = BatteryPowerSource.UNKNOWN, isCharging = false,
            healthStatus = BatteryHealthStatus.GOOD, temperatureCelsius = 30f,
            voltageVolts = 4.1f, technology = "Li-poly", chargeCounterMicroAh = null,
            currentNowMicroA = null, currentAverageMicroA = null, energyCounterNwh = null,
            capacityPercent = 91, chargeTimeRemainingMillis = null, refreshedAtMillis = 1L
        )
        override fun observeBatteryUpdates(): Flow<BatterySnapshot> = flowOf(snapshot)
        override suspend fun getCurrentBatterySnapshot(): BatterySnapshot = snapshot
    }

    private class FakeStorageRepository : StorageRepository {
        override suspend fun getStorageSnapshot(): StorageSnapshot = StorageSnapshot(
            internal = InternalStorageInfo(
                totalBytes = 200L * 1024L * 1024L * 1024L,
                availableBytes = 40L * 1024L * 1024L * 1024L,
                freeBytes = 40L * 1024L * 1024L * 1024L,
                usedBytes = 160L * 1024L * 1024L * 1024L,
                usagePercent = 80,
                blockSizeBytes = 4096L,
                totalBlocks = 2000L,
                availableBlocks = 400L,
                healthStatus = StorageHealthStatus.LOW
            ),
            volumes = emptyList(),
            categories = emptyList(),
            appStorage = AppStorageInfo(null, null, null, null, null, null),
            recommendations = emptyList(),
            refreshedAtMillis = 1L
        )
    }

    private class FakeMemoryRepository : MemoryRepository {
        private val snapshot = MemorySnapshot(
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
            refreshedAtMillis = 1L
        )
        override fun observeMemoryUpdates(intervalMillis: Long): Flow<MemorySnapshot> = flowOf(snapshot)
        override suspend fun getCurrentMemorySnapshot(): MemorySnapshot = snapshot
    }

    private class FakeNetworkRepository : NetworkRepository {
        private val snapshot = NetworkSnapshot(
            overview = NetworkOverview(
                isConnected = true,
                connectionType = NetworkConnectionType.WIFI,
                hasInternetCapability = true,
                isInternetValidated = true,
                isMetered = false,
                isNotRestricted = true,
                isCaptivePortal = false,
                isSuspended = false,
                isVpnActive = false,
                transports = listOf("WIFI")
            ),
            wifi = WifiNetworkInfo(true, true, 866, "5 GHz", 5180, -50, null),
            mobile = MobileNetworkInfo(false, false, NetworkGeneration.UNKNOWN, false, null),
            quality = NetworkQualityInfo(null, null, emptyList()),
            advanced = AdvancedNetworkInfo(null, emptyList(), emptyList(), null, null, null),
            refreshedAtMillis = 1L
        )
        override fun observeNetworkUpdates(): Flow<NetworkSnapshot> = flowOf(snapshot)
        override suspend fun getCurrentNetworkSnapshot(): NetworkSnapshot = snapshot
    }

    private class FakeTaskRepository : TaskRepository {
        override fun observeTasks(): Flow<List<Task>> = flowOf(emptyList())
        override fun observePendingCount(): Flow<Int> = flowOf(0)
        override suspend fun getTaskById(id: Long): Task? = null
        override suspend fun upsertTask(task: Task): Long = 0L
        override suspend fun setTaskCompleted(id: Long, completed: Boolean, updatedAtMillis: Long) = Unit
        override suspend fun deleteTask(id: Long) = Unit
    }

    private class FakeReminderRepository : ReminderRepository {
        override fun observeReminders(): Flow<List<Reminder>> = flowOf(emptyList())
        override fun observeUpcomingCount(): Flow<Int> = flowOf(0)
        override suspend fun getPendingReminders(): List<Reminder> = emptyList()
        override suspend fun getReminderById(id: Long): Reminder? = null
        override suspend fun upsertReminder(reminder: Reminder): Long = 0L
        override suspend fun setReminderCompleted(id: Long, completed: Boolean) = Unit
        override suspend fun deleteReminder(id: Long) = Unit
    }

    private class FakeHabitRepository : HabitRepository {
        override fun observeActiveHabits(): Flow<List<Habit>> = flowOf(emptyList())
        override fun observeArchivedHabits(): Flow<List<Habit>> = flowOf(emptyList())
        override fun observeHabitDetails(habitId: Long): Flow<HabitDetails?> = flowOf(null)
        override fun observeCompletionsInRange(startEpochDay: Long, endEpochDay: Long): Flow<List<HabitCompletion>> = flowOf(emptyList())
        override fun observeAllScheduleHistory(): Flow<List<HabitScheduleHistory>> = flowOf(emptyList())
        override suspend fun getHabitById(habitId: Long): Habit? = null
        override suspend fun createHabit(habit: Habit, effectiveFromEpochDay: Long): Long = 0L
        override suspend fun updateHabit(habit: Habit) = Unit
        override suspend fun changeHabitSchedule(habitId: Long, newSchedule: HabitSchedule, effectiveFromEpochDay: Long, updatedAtMillis: Long) = Unit
        override suspend fun setHabitArchived(habitId: Long, isArchived: Boolean, updatedAtMillis: Long) = Unit
        override suspend fun deleteHabit(habitId: Long) = Unit
        override suspend fun recordCompletion(habitId: Long, epochDay: Long, completedCount: Int, completedAtMillis: Long) = Unit
        override suspend fun incrementCompletion(habitId: Long, epochDay: Long, completedAtMillis: Long) = Unit
        override suspend fun removeCompletion(habitId: Long, epochDay: Long) = Unit
    }

    private class FakeGoalRepository : GoalRepository {
        override fun observeGoals(): Flow<List<GoalWithMilestones>> = flowOf(emptyList())
        override fun observeGoal(goalId: Long): Flow<GoalWithMilestones?> = flowOf(null)
        override suspend fun getGoalById(goalId: Long): GoalWithMilestones? = null
        override suspend fun createGoal(goal: Goal): Long = 0L
        override suspend fun updateGoal(goal: Goal) = Unit
        override suspend fun setGoalStatus(goalId: Long, status: GoalStatus, updatedAtMillis: Long) = Unit
        override suspend fun deleteGoal(goalId: Long) = Unit
        override suspend fun addMilestone(milestone: com.prem.tejas.domain.model.GoalMilestone): Long = 0L
        override suspend fun updateMilestone(milestone: com.prem.tejas.domain.model.GoalMilestone) = Unit
        override suspend fun reorderMilestones(goalId: Long, orderedMilestoneIds: List<Long>) = Unit
        override suspend fun setMilestoneCompleted(milestoneId: Long, isCompleted: Boolean, completedAtMillis: Long?) = Unit
        override suspend fun deleteMilestone(milestoneId: Long) = Unit
    }

    private class FakeCalendarRepository : CalendarRepository {
        override fun observeEventsInRange(rangeStartMillis: Long, rangeEndMillis: Long): Flow<List<CalendarEvent>> = flowOf(emptyList())
        override fun observeEventsForDate(dayStartMillis: Long, dayEndMillis: Long): Flow<List<CalendarEvent>> = flowOf(emptyList())
        override fun observeEventById(id: Long): Flow<CalendarEvent?> = flowOf(null)
        override suspend fun getEventById(id: Long): CalendarEvent? = null
        override suspend fun getUpcomingNotificationEvents(nowMillis: Long): List<CalendarEvent> = emptyList()
        override suspend fun insertEvent(event: CalendarEvent): Long = 0L
        override suspend fun updateEvent(event: CalendarEvent) = Unit
        override suspend fun deleteEvent(event: CalendarEvent) = Unit
        override suspend fun deleteEventById(id: Long) = Unit
    }

    private class FakeAppPreferencesProvider : AppPreferencesProvider {
        private val config = AssistantPreferencesResolver.resolve(null)
        override fun observeResolvedConfig(): Flow<ResolvedAssistantConfig> = flowOf(config)
        override suspend fun getResolvedConfig(): ResolvedAssistantConfig = config
    }
}

