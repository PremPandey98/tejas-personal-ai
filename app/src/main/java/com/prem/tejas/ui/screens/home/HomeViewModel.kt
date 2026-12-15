package com.prem.tejas.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prem.tejas.core.common.IoDispatcher
import com.prem.tejas.domain.model.BatterySnapshot
import com.prem.tejas.domain.model.CalendarEvent
import com.prem.tejas.domain.model.DashboardModuleData
import com.prem.tejas.domain.model.GoalWithMilestones
import com.prem.tejas.domain.model.Habit
import com.prem.tejas.domain.model.HabitCompletion
import com.prem.tejas.domain.model.HabitScheduleHistory
import com.prem.tejas.domain.model.MemorySnapshot
import com.prem.tejas.domain.model.NetworkSnapshot
import com.prem.tejas.domain.model.Reminder
import com.prem.tejas.domain.model.StorageSnapshot
import com.prem.tejas.domain.model.Task
import com.prem.tejas.domain.preferences.AppPreferencesProvider
import com.prem.tejas.domain.preferences.AssistantPreferencesResolver
import com.prem.tejas.domain.repository.BatteryRepository
import com.prem.tejas.domain.repository.CalendarRepository
import com.prem.tejas.domain.repository.GoalRepository
import com.prem.tejas.domain.repository.HabitRepository
import com.prem.tejas.domain.repository.MemoryRepository
import com.prem.tejas.domain.repository.NetworkRepository
import com.prem.tejas.domain.repository.ReminderRepository
import com.prem.tejas.domain.repository.StorageRepository
import com.prem.tejas.domain.repository.TaskRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val batteryRepository: BatteryRepository,
    private val storageRepository: StorageRepository,
    private val memoryRepository: MemoryRepository,
    private val networkRepository: NetworkRepository,
    private val taskRepository: TaskRepository,
    private val reminderRepository: ReminderRepository,
    private val habitRepository: HabitRepository,
    private val goalRepository: GoalRepository,
    private val calendarRepository: CalendarRepository,
    private val appPreferencesProvider: AppPreferencesProvider,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    private val zoneId: ZoneId = ZoneId.systemDefault()
    private val currentDate = MutableStateFlow(LocalDate.now(zoneId))
    private val storageState =
        MutableStateFlow<DashboardModuleData<StorageSnapshot>>(DashboardModuleData.Loading)
    private val todayError = MutableStateFlow<String?>(null)

    init {
        refreshStorage()
    }

    private val batteryFlow = batteryRepository.observeBatteryUpdates()
        .map<BatterySnapshot, DashboardModuleData<BatterySnapshot>> { DashboardModuleData.Available(it) }
        .catch { emit(DashboardModuleData.Unavailable(it.message ?: "Battery unavailable")) }

    private val memoryFlow = memoryRepository.observeMemoryUpdates(intervalMillis = 15_000L)
        .map<MemorySnapshot, DashboardModuleData<MemorySnapshot>> { DashboardModuleData.Available(it) }
        .catch { emit(DashboardModuleData.Unavailable(it.message ?: "Memory unavailable")) }

    private val networkFlow = networkRepository.observeNetworkUpdates()
        .map<NetworkSnapshot, DashboardModuleData<NetworkSnapshot>> { DashboardModuleData.Available(it) }
        .catch { emit(DashboardModuleData.Unavailable(it.message ?: "Network unavailable")) }

    private val deviceSummaryFlow = combine(
        batteryFlow,
        storageState,
        memoryFlow,
        networkFlow
    ) { battery, storage, memory, network ->
        HomeDeviceSummary(
            battery = HomeSummaryCalculator.mapBattery(battery),
            storage = HomeSummaryCalculator.mapStorage(storage),
            memory = HomeSummaryCalculator.mapMemory(memory),
            network = HomeSummaryCalculator.mapNetwork(network)
        )
    }

    private val todayCalendarEventsFlow = currentDate.flatMapLatest { date ->
        val (dayStart, dayEnd) = HomeSummaryCalculator.dayBoundsMillis(date, zoneId)
        calendarRepository.observeEventsForDate(dayStart, dayEnd)
            .catch { throwable ->
                todayError.value = throwable.message ?: "Unable to load calendar events."
                emit(emptyList())
            }
    }

    private val habitCompletionsFlow = currentDate.flatMapLatest { date ->
        habitRepository.observeCompletionsInRange(
            startEpochDay = 0L,
            endEpochDay = date.toEpochDay() + 1L
        ).catch { throwable ->
            todayError.value = throwable.message ?: "Unable to load habit completions."
            emit(emptyList())
        }
    }

    private val habitBundleFlow = combine(
        habitRepository.observeActiveHabits().catch {
            todayError.value = it.message ?: "Unable to load habits."
            emit(emptyList())
        },
        habitCompletionsFlow,
        habitRepository.observeAllScheduleHistory().catch {
            todayError.value = it.message ?: "Unable to load habit schedules."
            emit(emptyList())
        }
    ) { habits, completions, history ->
        HabitBundle(habits, completions, history)
    }

    private val tasksAndRemindersFlow = combine(
        taskRepository.observeTasks().catch {
            todayError.value = it.message ?: "Unable to load tasks."
            emit(emptyList())
        },
        reminderRepository.observeReminders().catch {
            todayError.value = it.message ?: "Unable to load reminders."
            emit(emptyList())
        },
        goalRepository.observeGoals().catch {
            todayError.value = it.message ?: "Unable to load goals."
            emit(emptyList())
        }
    ) { tasks, reminders, goals ->
        TaskReminderGoalBundle(tasks, reminders, goals)
    }

    private val todaySummaryFlow = combine(
        currentDate,
        tasksAndRemindersFlow,
        habitBundleFlow,
        todayCalendarEventsFlow,
        todayError
    ) { date, taskReminderGoal, habitsBundle, calendarEvents, error ->
        HomeTodaySummary(
            date = date,
            isLoading = false,
            errorMessage = error,
            tasks = HomeSummaryCalculator.calculateTodayTasks(taskReminderGoal.tasks, date, zoneId),
            reminders = HomeSummaryCalculator.calculateTodayReminders(
                taskReminderGoal.reminders,
                date,
                zoneId
            ),
            habits = HomeSummaryCalculator.calculateTodayHabits(
                activeHabits = habitsBundle.habits,
                completions = habitsBundle.completions,
                scheduleHistory = habitsBundle.history,
                today = date,
                zoneId = zoneId
            ),
            goals = HomeSummaryCalculator.calculateGoalsSummary(
                goalsWithMilestones = taskReminderGoal.goals,
                todayEpochDay = date.toEpochDay()
            ),
            calendar = HomeSummaryCalculator.mapTodayCalendarEvents(
                events = calendarEvents,
                today = date,
                zoneId = zoneId
            )
        )
    }

    private val allowAssistantSuggestionsFlow = appPreferencesProvider.observeResolvedConfig()
        .map { it.proactivityPolicy.allowUnsolicitedSuggestions }
        .catch { emit(AssistantPreferencesResolver.resolve(null).proactivityPolicy.allowUnsolicitedSuggestions) }

    val uiState: StateFlow<HomeUiState> = combine(
        todaySummaryFlow,
        deviceSummaryFlow,
        allowAssistantSuggestionsFlow
    ) { today, device, allowSuggestions ->
        HomeUiState(
            today = today,
            device = device,
            allowAssistantSuggestions = allowSuggestions
        )
    }
        .flowOn(ioDispatcher)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = HomeUiState()
        )

    fun onResume() {
        val nowDate = LocalDate.now(zoneId)
        if (currentDate.value != nowDate) {
            currentDate.value = nowDate
        }
        refreshStorage()
    }

    fun refreshStorage() {
        viewModelScope.launch {
            storageState.value = runCatching { storageRepository.getStorageSnapshot() }
                .fold(
                    onSuccess = { DashboardModuleData.Available(it) },
                    onFailure = { DashboardModuleData.Unavailable(it.message ?: "Storage unavailable") }
                )
        }
    }

    private data class HabitBundle(
        val habits: List<Habit>,
        val completions: List<HabitCompletion>,
        val history: List<HabitScheduleHistory>
    )

    private data class TaskReminderGoalBundle(
        val tasks: List<Task>,
        val reminders: List<Reminder>,
        val goals: List<GoalWithMilestones>
    )
}

