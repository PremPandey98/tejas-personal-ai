package com.prem.tejas.ui.screens.habits

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prem.tejas.domain.calculator.HabitStreakCalculator
import com.prem.tejas.domain.model.Habit
import com.prem.tejas.domain.model.HabitCategory
import com.prem.tejas.domain.model.HabitCompletion
import com.prem.tejas.domain.model.HabitSchedule
import com.prem.tejas.domain.model.HabitScheduleHistory
import com.prem.tejas.domain.model.HabitScheduleType
import com.prem.tejas.domain.repository.HabitRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

@HiltViewModel
class HabitViewModel @Inject constructor(
    private val habitRepository: HabitRepository
) : ViewModel() {

    private val zoneId: ZoneId
        get() = ZoneId.systemDefault()

    private val selectedFilter = MutableStateFlow(HabitFilter.ALL)
    private val selectedCategory = MutableStateFlow<HabitCategory?>(null)
    private val editorState = MutableStateFlow<HabitEditorState?>(null)
    private val historyHabitId = MutableStateFlow<Long?>(null)
    private val habitPendingDeletion = MutableStateFlow<Habit?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)

    private val _events = MutableSharedFlow<HabitUiEvent>()
    val events: SharedFlow<HabitUiEvent> = _events.asSharedFlow()

    private val activeHabitsFlow = habitRepository.observeActiveHabits()
        .catch { throwable ->
            errorMessage.value = throwable.message ?: "Unable to load habits."
            emit(emptyList())
        }

    private val archivedHabitsFlow = habitRepository.observeArchivedHabits()
        .catch { throwable ->
            errorMessage.value = throwable.message ?: "Unable to load archived habits."
            emit(emptyList())
        }

    private val completionsFlow = habitRepository.observeCompletionsInRange(
        startEpochDay = 0L,
        endEpochDay = LocalDate.now(zoneId).toEpochDay() + 1L
    ).catch { throwable ->
        errorMessage.value = throwable.message ?: "Unable to load habit completions."
        emit(emptyList())
    }

    private val scheduleHistoryFlow = habitRepository.observeAllScheduleHistory()
        .catch { throwable ->
            errorMessage.value = throwable.message ?: "Unable to load schedule history."
            emit(emptyList())
        }

    private val dataFlow = combine(
        activeHabitsFlow,
        archivedHabitsFlow,
        completionsFlow,
        scheduleHistoryFlow
    ) { active, archived, completions, history ->
        HabitDataBundle(active, archived, completions, history)
    }

    private val controlsFlow = combine(
        selectedFilter,
        selectedCategory,
        editorState,
        historyHabitId,
        habitPendingDeletion,
        errorMessage
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        HabitControlBundle(
            filter = values[0] as HabitFilter,
            category = values[1] as HabitCategory?,
            editor = values[2] as HabitEditorState?,
            historyId = values[3] as Long?,
            pendingDelete = values[4] as Habit?,
            error = values[5] as String?
        )
    }

    val uiState: StateFlow<HabitUiState> = combine(dataFlow, controlsFlow) { data, controls ->
        val today = LocalDate.now(zoneId)
        val completionsByHabit = data.completions.groupBy { it.habitId }
        val historyByHabit = data.history.groupBy { it.habitId }

        val activeModels = data.active.map { habit ->
            buildHabitCardModel(
                habit = habit,
                completions = completionsByHabit[habit.id].orEmpty(),
                scheduleHistory = historyByHabit[habit.id].orEmpty(),
                today = today
            )
        }

        val scheduledToday = activeModels.filter { it.stats.isScheduledToday }
        val completedTodayCount = scheduledToday.count { it.stats.isCompletedToday }
        val scheduledTodayCount = scheduledToday.size
        val dailyFraction = if (scheduledTodayCount == 0) {
            0f
        } else {
            completedTodayCount.toFloat() / scheduledTodayCount.toFloat()
        }
        val avgWeekly = if (activeModels.isEmpty()) {
            0
        } else {
            activeModels.sumOf { it.stats.weeklyCompletionPercent } / activeModels.size
        }
        val bestStreak = activeModels.maxOfOrNull { it.stats.currentStreak } ?: 0

        val filteredByCategory = activeModels.filter { model ->
            controls.category == null || model.habit.category == controls.category
        }

        val visible = when (controls.filter) {
            HabitFilter.ALL -> filteredByCategory
            HabitFilter.TODAY -> filteredByCategory.filter { it.stats.isScheduledToday }
            HabitFilter.COMPLETED -> filteredByCategory.filter {
                it.stats.isScheduledToday && it.stats.isCompletedToday
            }
            HabitFilter.PENDING -> filteredByCategory.filter {
                it.stats.isScheduledToday && !it.stats.isCompletedToday
            }
            HabitFilter.ARCHIVED -> emptyList()
        }

        val filteredArchived = data.archived.filter { habit ->
            controls.category == null || habit.category == controls.category
        }

        HabitUiState(
            isLoading = false,
            activeHabits = activeModels,
            archivedHabits = filteredArchived,
            visibleHabits = visible,
            selectedFilter = controls.filter,
            selectedCategory = controls.category,
            completedTodayCount = completedTodayCount,
            scheduledTodayCount = scheduledTodayCount,
            dailyProgressFraction = dailyFraction,
            averageWeeklyPercent = avgWeekly,
            bestCurrentStreak = bestStreak,
            editorState = controls.editor,
            historyHabit = activeModels.firstOrNull { it.habit.id == controls.historyId },
            habitPendingDeletion = controls.pendingDelete,
            errorMessage = controls.error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HabitUiState(isLoading = true)
    )

    fun onFilterSelected(filter: HabitFilter) {
        selectedFilter.value = filter
    }

    fun onCategorySelected(category: HabitCategory?) {
        selectedCategory.value = if (selectedCategory.value == category) null else category
    }

    fun onOpenCreateHabit() {
        editorState.value = HabitEditorState()
    }

    fun onOpenEditHabit(habit: Habit) {
        val selectedDays = if (habit.schedule.scheduleType == HabitScheduleType.DAILY) {
            DayOfWeek.entries.toSet()
        } else {
            DayOfWeek.entries.filter { day ->
                (habit.schedule.weekdayMask and HabitSchedule.bitFor(day)) != 0
            }.toSet()
        }
        editorState.value = HabitEditorState(
            editingHabitId = habit.id,
            title = habit.title,
            description = habit.description,
            category = habit.category,
            scheduleType = habit.schedule.scheduleType,
            selectedWeekdays = selectedDays,
            dailyTarget = habit.schedule.dailyTarget,
            createdAtMillis = habit.createdAtMillis
        )
    }

    fun onDismissEditor() {
        editorState.value = null
    }

    fun onEditorTitleChanged(title: String) {
        editorState.update { it?.copy(title = title, titleError = null) }
    }

    fun onEditorDescriptionChanged(description: String) {
        editorState.update { it?.copy(description = description) }
    }

    fun onEditorCategoryChanged(category: HabitCategory) {
        editorState.update { it?.copy(category = category) }
    }

    fun onEditorScheduleTypeChanged(scheduleType: HabitScheduleType) {
        editorState.update { current ->
            if (current == null) return@update null
            val days = if (scheduleType == HabitScheduleType.DAILY) {
                DayOfWeek.entries.toSet()
            } else if (current.selectedWeekdays.isEmpty()) {
                setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
            } else {
                current.selectedWeekdays
            }
            current.copy(
                scheduleType = scheduleType,
                selectedWeekdays = days,
                scheduleError = null
            )
        }
    }

    fun onEditorWeekdayToggled(day: DayOfWeek) {
        editorState.update { current ->
            if (current == null) return@update null
            val updated = if (day in current.selectedWeekdays) {
                current.selectedWeekdays - day
            } else {
                current.selectedWeekdays + day
            }
            current.copy(selectedWeekdays = updated, scheduleError = null)
        }
    }

    fun onEditorDailyTargetChanged(delta: Int) {
        editorState.update { current ->
            if (current == null) return@update null
            val next = (current.dailyTarget + delta).coerceIn(1, 50)
            current.copy(dailyTarget = next, scheduleError = null)
        }
    }

    fun onSaveHabit() {
        val current = editorState.value ?: return
        val trimmedTitle = current.title.trim()
        if (trimmedTitle.isEmpty()) {
            editorState.value = current.copy(titleError = "Habit title is required.")
            return
        }
        if (current.scheduleType == HabitScheduleType.WEEKLY && current.selectedWeekdays.isEmpty()) {
            editorState.value = current.copy(scheduleError = "Select at least one weekday.")
            return
        }
        if (current.dailyTarget < 1) {
            editorState.value = current.copy(scheduleError = "Daily target must be at least 1.")
            return
        }

        val mask = if (current.scheduleType == HabitScheduleType.DAILY) {
            HabitSchedule.ALL_DAYS_MASK
        } else {
            HabitSchedule.maskFor(current.selectedWeekdays)
        }
        val schedule = HabitSchedule(
            scheduleType = current.scheduleType,
            weekdayMask = mask,
            dailyTarget = current.dailyTarget
        )

        editorState.value = current.copy(isSaving = true)
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val todayEpochDay = LocalDate.now(zoneId).toEpochDay()
            val habit = Habit(
                id = current.editingHabitId ?: 0L,
                title = trimmedTitle,
                description = current.description.trim(),
                category = current.category,
                schedule = schedule,
                isArchived = false,
                createdAtMillis = current.createdAtMillis ?: now,
                updatedAtMillis = now
            )

            runCatching {
                if (current.isEditing) {
                    habitRepository.updateHabit(habit)
                } else {
                    habitRepository.createHabit(habit, effectiveFromEpochDay = todayEpochDay)
                }
            }.onSuccess {
                editorState.value = null
                _events.emit(
                    HabitUiEvent.ShowMessage(
                        if (current.isEditing) "Habit updated" else "Habit created"
                    )
                )
            }.onFailure { throwable ->
                editorState.update { it?.copy(isSaving = false) }
                errorMessage.value = throwable.message ?: "Unable to save habit."
            }
        }
    }

    fun onIncrementTodayCompletion(model: HabitCardModel) {
        if (!model.stats.isScheduledToday) return
        if (model.stats.todayCompletedCount >= model.stats.todayTargetCount) return

        val todayEpochDay = LocalDate.now(zoneId).toEpochDay()
        viewModelScope.launch {
            runCatching {
                habitRepository.incrementCompletion(
                    habitId = model.habit.id,
                    epochDay = todayEpochDay
                )
            }.onFailure { throwable ->
                errorMessage.value = throwable.message ?: "Unable to update completion."
            }
        }
    }

    fun onResetTodayCompletion(model: HabitCardModel) {
        if (model.stats.todayCompletedCount <= 0) return
        val todayEpochDay = LocalDate.now(zoneId).toEpochDay()
        viewModelScope.launch {
            runCatching {
                habitRepository.removeCompletion(
                    habitId = model.habit.id,
                    epochDay = todayEpochDay
                )
            }.onFailure { throwable ->
                errorMessage.value = throwable.message ?: "Unable to reset completion."
            }
        }
    }

    fun onArchiveHabit(habit: Habit) {
        viewModelScope.launch {
            runCatching {
                habitRepository.setHabitArchived(habit.id, isArchived = true)
            }.onSuccess {
                if (historyHabitId.value == habit.id) historyHabitId.value = null
                _events.emit(HabitUiEvent.ShowMessage("Habit archived"))
            }.onFailure { throwable ->
                errorMessage.value = throwable.message ?: "Unable to archive habit."
            }
        }
    }

    fun onUnarchiveHabit(habit: Habit) {
        viewModelScope.launch {
            runCatching {
                habitRepository.setHabitArchived(habit.id, isArchived = false)
            }.onSuccess {
                _events.emit(HabitUiEvent.ShowMessage("Habit restored"))
            }.onFailure { throwable ->
                errorMessage.value = throwable.message ?: "Unable to restore habit."
            }
        }
    }

    fun onOpenHistory(habitId: Long) {
        historyHabitId.value = habitId
    }

    fun onDismissHistory() {
        historyHabitId.value = null
    }

    fun onRequestDeleteHabit(habit: Habit) {
        habitPendingDeletion.value = habit
    }

    fun onDismissDeleteDialog() {
        habitPendingDeletion.value = null
    }

    fun onConfirmDeleteHabit() {
        val target = habitPendingDeletion.value ?: return
        habitPendingDeletion.value = null
        editorState.value = null
        if (historyHabitId.value == target.id) historyHabitId.value = null
        viewModelScope.launch {
            runCatching {
                habitRepository.deleteHabit(target.id)
            }.onSuccess {
                _events.emit(HabitUiEvent.ShowMessage("Habit deleted"))
            }.onFailure { throwable ->
                errorMessage.value = throwable.message ?: "Unable to delete habit."
            }
        }
    }

    fun clearError() {
        errorMessage.value = null
    }

    private fun buildHabitCardModel(
        habit: Habit,
        completions: List<HabitCompletion>,
        scheduleHistory: List<HabitScheduleHistory>,
        today: LocalDate
    ): HabitCardModel {
        val stats = HabitStreakCalculator.calculateStats(
            habit = habit,
            completions = completions,
            scheduleHistory = scheduleHistory,
            today = today,
            zoneId = zoneId
        )

        val completionByDay = completions.associateBy { it.epochDay }
        val createdDate = Instant.ofEpochMilli(habit.createdAtMillis)
            .atZone(zoneId)
            .toLocalDate()
        val earliestHistoryDate = scheduleHistory.minOfOrNull { it.effectiveFromEpochDay }
            ?.let { LocalDate.ofEpochDay(it) }
        val startBoundary = listOfNotNull(createdDate, earliestHistoryDate).minOrNull() ?: createdDate

        val sevenDays = (6L downTo 0L).map { offset ->
            val date = today.minusDays(offset)
            val completion = completionByDay[date.toEpochDay()]
            val schedule = HabitStreakCalculator.resolveScheduleForDate(habit, scheduleHistory, date)
            val target = (completion?.targetCountSnapshot ?: schedule.dailyTarget).coerceAtLeast(1)
            val completedCount = completion?.completedCount ?: 0

            val status = when {
                date.isBefore(startBoundary) && completion == null -> HabitDayStatus.BEFORE_START
                !schedule.isScheduledOn(date) -> HabitDayStatus.REST
                completedCount >= target -> HabitDayStatus.COMPLETED
                date == today -> HabitDayStatus.PENDING_TODAY
                else -> HabitDayStatus.MISSED
            }

            HabitDayHistoryItem(
                date = date,
                status = status,
                completedCount = completedCount,
                targetCount = target
            )
        }

        return HabitCardModel(
            habit = habit,
            stats = stats,
            sevenDayHistory = sevenDays
        )
    }

    private data class HabitDataBundle(
        val active: List<Habit>,
        val archived: List<Habit>,
        val completions: List<HabitCompletion>,
        val history: List<HabitScheduleHistory>
    )

    private data class HabitControlBundle(
        val filter: HabitFilter,
        val category: HabitCategory?,
        val editor: HabitEditorState?,
        val historyId: Long?,
        val pendingDelete: Habit?,
        val error: String?
    )
}

