package com.prem.tejas.ui.screens.habits

import com.prem.tejas.domain.model.Habit
import com.prem.tejas.domain.model.HabitCategory
import com.prem.tejas.domain.model.HabitCompletion
import com.prem.tejas.domain.model.HabitDetails
import com.prem.tejas.domain.model.HabitSchedule
import com.prem.tejas.domain.model.HabitScheduleHistory
import com.prem.tejas.domain.model.HabitScheduleType
import com.prem.tejas.domain.repository.HabitRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class HabitViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRepository: FakeHabitRepository
    private lateinit var viewModel: HabitViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeRepository = FakeHabitRepository()
        viewModel = HabitViewModel(fakeRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialState_isLoadingThenEmptyWhenNoHabits() = runTest {
        assertTrue(viewModel.uiState.value.isLoading)

        val job = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isLoading)
        assertTrue(viewModel.uiState.value.activeHabits.isEmpty())
        assertTrue(viewModel.uiState.value.visibleHabits.isEmpty())

        job.cancel()
    }

    @Test
    fun createHabit_validatesTitleAndWeeklyDaysAndPersists() = runTest {
        val job = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        viewModel.onOpenCreateHabit()
        viewModel.onEditorTitleChanged("   ")
        viewModel.onSaveHabit()
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.editorState?.titleError)

        viewModel.onEditorTitleChanged("Morning Stretch")
        viewModel.onEditorScheduleTypeChanged(HabitScheduleType.WEEKLY)
        // Deselect all days
        viewModel.uiState.value.editorState!!.selectedWeekdays.toList().forEach { day ->
            viewModel.onEditorWeekdayToggled(day)
        }
        viewModel.onSaveHabit()
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.editorState?.scheduleError)

        // Select Monday..Sunday so today is scheduled
        DayOfWeek.entries.forEach { viewModel.onEditorWeekdayToggled(it) }
        viewModel.onEditorCategoryChanged(HabitCategory.FITNESS)
        viewModel.onSaveHabit()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.editorState)
        assertEquals(1, viewModel.uiState.value.activeHabits.size)
        assertEquals("Morning Stretch", viewModel.uiState.value.activeHabits.single().habit.title)
        assertEquals(HabitCategory.FITNESS, viewModel.uiState.value.activeHabits.single().habit.category)

        job.cancel()
    }

    @Test
    fun dailyCompletionAndMultipleTargets_preventsExceedingTarget() = runTest {
        val job = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        viewModel.onOpenCreateHabit()
        viewModel.onEditorTitleChanged("Hydrate")
        viewModel.onEditorDailyTargetChanged(2) // target = 3
        viewModel.onSaveHabit()
        advanceUntilIdle()

        // Increment 1/3, 2/3, 3/3
        repeat(3) {
            viewModel.onIncrementTodayCompletion(viewModel.uiState.value.activeHabits.single())
            advanceUntilIdle()
        }
        val doneModel = viewModel.uiState.value.activeHabits.single()
        assertEquals(3, doneModel.stats.todayCompletedCount)
        assertEquals(3, doneModel.stats.todayTargetCount)
        assertTrue(doneModel.stats.isCompletedToday)
        assertEquals(1, viewModel.uiState.value.completedTodayCount)

        // 4th increment must NOT exceed target (stays 3/3)
        viewModel.onIncrementTodayCompletion(doneModel)
        advanceUntilIdle()
        assertEquals(3, viewModel.uiState.value.activeHabits.single().stats.todayCompletedCount)

        job.cancel()
    }

    @Test
    fun editArchiveAndUnarchive_updatesListsAndFilters() = runTest {
        val job = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        viewModel.onOpenCreateHabit()
        viewModel.onEditorTitleChanged("Read")
        viewModel.onSaveHabit()
        advanceUntilIdle()

        val habit = viewModel.uiState.value.activeHabits.single().habit
        viewModel.onOpenEditHabit(habit)
        viewModel.onEditorTitleChanged("Read 20m")
        viewModel.onEditorDescriptionChanged("Evening book")
        viewModel.onSaveHabit()
        advanceUntilIdle()

        assertEquals("Read 20m", viewModel.uiState.value.activeHabits.single().habit.title)

        viewModel.onArchiveHabit(viewModel.uiState.value.activeHabits.single().habit)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.activeHabits.isEmpty())
        assertEquals(1, viewModel.uiState.value.archivedHabits.size)

        viewModel.onFilterSelected(HabitFilter.ARCHIVED)
        advanceUntilIdle()
        viewModel.onUnarchiveHabit(viewModel.uiState.value.archivedHabits.single())
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.activeHabits.size)
        assertTrue(viewModel.uiState.value.archivedHabits.isEmpty())

        job.cancel()
    }

    @Test
    fun streaksWeeklyPercentAndSameDayScheduleChange_preserveHistoryAndTodaySchedule() = runTest {
        val today = LocalDate.now(ZoneId.systemDefault())
        val created = today.minusDays(4)
        val createdMillis = created.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

        val habitId = fakeRepository.createHabit(
            habit = Habit(
                title = "Focus Block",
                schedule = HabitSchedule(HabitScheduleType.DAILY, HabitSchedule.ALL_DAYS_MASK, 1),
                createdAtMillis = createdMillis,
                updatedAtMillis = createdMillis
            ),
            effectiveFromEpochDay = created.toEpochDay()
        )
        // Complete past 4 days + today = 5 day streak, 100% weekly
        (0L..4L).forEach { offset ->
            fakeRepository.recordCompletion(
                habitId = habitId,
                epochDay = created.plusDays(offset).toEpochDay(),
                completedCount = 1,
                completedAtMillis = createdMillis + offset
            )
        }

        val job = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        val beforeEdit = viewModel.uiState.value.activeHabits.single()
        assertEquals(5, beforeEdit.stats.currentStreak)
        assertEquals(5, beforeEdit.stats.longestStreak)
        assertEquals(100, beforeEdit.stats.weeklyCompletionPercent)

        // Edit schedule today to Weekly (only tomorrow's weekday) with dailyTarget = 3
        // Rule: schedule change today takes effect tomorrow -> today's streak & completion remain intact!
        val tomorrowDay = today.plusDays(1).dayOfWeek
        viewModel.onOpenEditHabit(beforeEdit.habit)
        viewModel.onEditorScheduleTypeChanged(HabitScheduleType.WEEKLY)
        DayOfWeek.entries.filter { it != tomorrowDay }.forEach { viewModel.onEditorWeekdayToggled(it) }
        viewModel.onEditorDailyTargetChanged(2) // target = 3
        viewModel.onSaveHabit()
        advanceUntilIdle()

        val afterEdit = viewModel.uiState.value.activeHabits.single()
        assertTrue(afterEdit.stats.isScheduledToday)
        assertTrue(afterEdit.stats.isCompletedToday)
        assertEquals(5, afterEdit.stats.currentStreak)
        assertEquals(5, afterEdit.stats.longestStreak)
        assertEquals(100, afterEdit.stats.weeklyCompletionPercent)

        job.cancel()
    }

    @Test
    fun repositoryError_exposesErrorMessageInUiState() = runTest {
        val failingRepo = object : HabitRepository by fakeRepository {
            override fun observeActiveHabits(): Flow<List<Habit>> = flow {
                throw IllegalStateException("Database read failed")
            }
        }
        val errorVm = HabitViewModel(failingRepo)
        val job = launch { errorVm.uiState.collect() }
        advanceUntilIdle()

        assertEquals("Database read failed", errorVm.uiState.value.errorMessage)
        errorVm.clearError()
        advanceUntilIdle()
        assertNull(errorVm.uiState.value.errorMessage)

        job.cancel()
    }

    private class FakeHabitRepository : HabitRepository {
        private var nextHabitId = 1L
        private var nextCompletionId = 1L
        private var nextHistoryId = 1L

        private val habits = MutableStateFlow<List<Habit>>(emptyList())
        private val completions = MutableStateFlow<List<HabitCompletion>>(emptyList())
        private val history = MutableStateFlow<List<HabitScheduleHistory>>(emptyList())

        override fun observeActiveHabits(): Flow<List<Habit>> =
            habits.map { list -> list.filter { !it.isArchived } }

        override fun observeArchivedHabits(): Flow<List<Habit>> =
            habits.map { list -> list.filter { it.isArchived } }

        override fun observeHabitDetails(habitId: Long): Flow<HabitDetails?> =
            combine(habits, completions, history) { h, c, s ->
                h.firstOrNull { it.id == habitId }?.let { habit ->
                    HabitDetails(
                        habit = habit,
                        completions = c.filter { it.habitId == habitId },
                        scheduleHistory = s.filter { it.habitId == habitId }
                    )
                }
            }

        override fun observeCompletionsInRange(
            startEpochDay: Long,
            endEpochDay: Long
        ): Flow<List<HabitCompletion>> = completions.map { list ->
            list.filter { it.epochDay in startEpochDay..endEpochDay }
        }

        override fun observeAllScheduleHistory(): Flow<List<HabitScheduleHistory>> = history

        override suspend fun getHabitById(habitId: Long): Habit? =
            habits.value.firstOrNull { it.id == habitId }

        override suspend fun createHabit(habit: Habit, effectiveFromEpochDay: Long): Long {
            val id = nextHabitId++
            habits.value = habits.value + habit.copy(id = id)
            history.value = history.value + HabitScheduleHistory(
                id = nextHistoryId++,
                habitId = id,
                schedule = habit.schedule,
                effectiveFromEpochDay = effectiveFromEpochDay,
                recordedAtMillis = habit.createdAtMillis
            )
            return id
        }

        override suspend fun updateHabit(habit: Habit) {
            val previous = habits.value.firstOrNull { it.id == habit.id } ?: return
            habits.value = habits.value.map { if (it.id == habit.id) habit else it }
            if (previous.schedule != habit.schedule) {
                val nextDay = LocalDate.now(ZoneId.systemDefault()).plusDays(1).toEpochDay()
                history.value = history.value + HabitScheduleHistory(
                    id = nextHistoryId++,
                    habitId = habit.id,
                    schedule = habit.schedule,
                    effectiveFromEpochDay = nextDay,
                    recordedAtMillis = habit.updatedAtMillis
                )
            }
        }

        override suspend fun changeHabitSchedule(
            habitId: Long,
            newSchedule: HabitSchedule,
            effectiveFromEpochDay: Long,
            updatedAtMillis: Long
        ) {
            habits.value = habits.value.map {
                if (it.id == habitId) it.copy(schedule = newSchedule, updatedAtMillis = updatedAtMillis) else it
            }
            history.value = history.value + HabitScheduleHistory(
                id = nextHistoryId++,
                habitId = habitId,
                schedule = newSchedule,
                effectiveFromEpochDay = effectiveFromEpochDay,
                recordedAtMillis = updatedAtMillis
            )
        }

        override suspend fun setHabitArchived(habitId: Long, isArchived: Boolean, updatedAtMillis: Long) {
            habits.value = habits.value.map {
                if (it.id == habitId) it.copy(isArchived = isArchived, updatedAtMillis = updatedAtMillis) else it
            }
        }

        override suspend fun deleteHabit(habitId: Long) {
            habits.value = habits.value.filterNot { it.id == habitId }
            completions.value = completions.value.filterNot { it.habitId == habitId }
            history.value = history.value.filterNot { it.habitId == habitId }
        }

        override suspend fun recordCompletion(
            habitId: Long,
            epochDay: Long,
            completedCount: Int,
            completedAtMillis: Long
        ) {
            val habit = getHabitById(habitId) ?: return
            val existing = completions.value.firstOrNull { it.habitId == habitId && it.epochDay == epochDay }
            if (existing != null) {
                completions.value = completions.value.map {
                    if (it.id == existing.id) it.copy(completedCount = completedCount, completedAtMillis = completedAtMillis)
                    else it
                }
            } else {
                completions.value = completions.value + HabitCompletion(
                    id = nextCompletionId++,
                    habitId = habitId,
                    epochDay = epochDay,
                    completedCount = completedCount,
                    targetCountSnapshot = habit.schedule.dailyTarget,
                    completedAtMillis = completedAtMillis
                )
            }
        }

        override suspend fun incrementCompletion(habitId: Long, epochDay: Long, completedAtMillis: Long) {
            val current = completions.value
                .firstOrNull { it.habitId == habitId && it.epochDay == epochDay }
                ?.completedCount ?: 0
            recordCompletion(habitId, epochDay, current + 1, completedAtMillis)
        }

        override suspend fun removeCompletion(habitId: Long, epochDay: Long) {
            completions.value = completions.value.filterNot {
                it.habitId == habitId && it.epochDay == epochDay
            }
        }
    }
}

