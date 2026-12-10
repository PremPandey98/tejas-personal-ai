package com.prem.tejas.data.repository

import com.prem.tejas.data.local.DatabaseTransactionRunner
import com.prem.tejas.data.local.converter.TejasTypeConverters
import com.prem.tejas.data.local.dao.GoalDao
import com.prem.tejas.data.local.dao.GoalMilestoneDao
import com.prem.tejas.data.local.dao.HabitCompletionDao
import com.prem.tejas.data.local.dao.HabitDao
import com.prem.tejas.data.local.dao.HabitScheduleHistoryDao
import com.prem.tejas.data.local.entity.GoalEntity
import com.prem.tejas.data.local.entity.GoalMilestoneEntity
import com.prem.tejas.data.local.entity.GoalWithMilestonesRelation
import com.prem.tejas.data.local.entity.HabitCompletionEntity
import com.prem.tejas.data.local.entity.HabitEntity
import com.prem.tejas.data.local.entity.HabitScheduleHistoryEntity
import com.prem.tejas.domain.model.Goal
import com.prem.tejas.domain.model.GoalCategory
import com.prem.tejas.domain.model.GoalMilestone
import com.prem.tejas.domain.model.GoalProgressMode
import com.prem.tejas.domain.model.GoalStatus
import com.prem.tejas.domain.model.Habit
import com.prem.tejas.domain.model.HabitCategory
import com.prem.tejas.domain.model.HabitSchedule
import com.prem.tejas.domain.model.HabitScheduleType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek

@OptIn(ExperimentalCoroutinesApi::class)
class HabitAndGoalRepositoryImplTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val transactionRunner = object : DatabaseTransactionRunner {
        override suspend fun <T> runInTransaction(block: suspend () -> T): T = block()
    }

    private val fakeHabitDao = FakeHabitDao()
    private val fakeCompletionDao = FakeHabitCompletionDao()
    private val fakeHistoryDao = FakeHabitScheduleHistoryDao()

    private val habitRepository = HabitRepositoryImpl(
        habitDao = fakeHabitDao,
        habitCompletionDao = fakeCompletionDao,
        habitScheduleHistoryDao = fakeHistoryDao,
        transactionRunner = transactionRunner,
        ioDispatcher = testDispatcher
    )

    private val fakeGoalDao = FakeGoalDao()
    private val fakeMilestoneDao = FakeGoalMilestoneDao(fakeGoalDao)

    private val goalRepository = GoalRepositoryImpl(
        goalDao = fakeGoalDao,
        goalMilestoneDao = fakeMilestoneDao,
        transactionRunner = transactionRunner,
        ioDispatcher = testDispatcher
    )

    @Test
    fun createHabit_writesInitialScheduleHistoryAndPreventsDuplicateCompletions() = runTest {
        val habitId = habitRepository.createHabit(
            habit = Habit(
                title = "Read 20 pages",
                category = HabitCategory.LEARNING,
                schedule = HabitSchedule(HabitScheduleType.DAILY, HabitSchedule.ALL_DAYS_MASK, dailyTarget = 2),
                createdAtMillis = 1_000L,
                updatedAtMillis = 1_000L
            ),
            effectiveFromEpochDay = 20_000L
        )

        val details = habitRepository.observeHabitDetails(habitId).first()
        assertNotNull(details)
        assertEquals(1, details?.scheduleHistory?.size)
        assertEquals(20_000L, details?.scheduleHistory?.first()?.effectiveFromEpochDay)

        // Increment twice on the same date -> single completion row, count = 2
        habitRepository.incrementCompletion(habitId, epochDay = 20_000L, completedAtMillis = 2_000L)
        habitRepository.incrementCompletion(habitId, epochDay = 20_000L, completedAtMillis = 3_000L)

        val completions = habitRepository.observeCompletionsInRange(20_000L, 20_000L).first()
        assertEquals(1, completions.size)
        assertEquals(2, completions.single().completedCount)
        assertEquals(2, completions.single().targetCountSnapshot)
    }

    @Test
    fun changeHabitSchedule_updatesHabitAndAppendsHistoryWithoutOverwritingPriorEntries() = runTest {
        val habitId = habitRepository.createHabit(
            habit = Habit(
                title = "Workout",
                schedule = HabitSchedule(HabitScheduleType.DAILY, HabitSchedule.ALL_DAYS_MASK, 1),
                createdAtMillis = 1_000L,
                updatedAtMillis = 1_000L
            ),
            effectiveFromEpochDay = 20_000L
        )

        val weekly = HabitSchedule(
            scheduleType = HabitScheduleType.WEEKLY,
            weekdayMask = HabitSchedule.maskFor(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)),
            dailyTarget = 1
        )
        habitRepository.changeHabitSchedule(
            habitId = habitId,
            newSchedule = weekly,
            effectiveFromEpochDay = 20_010L,
            updatedAtMillis = 5_000L
        )

        val details = habitRepository.observeHabitDetails(habitId).first()!!
        assertEquals(weekly, details.habit.schedule)
        assertEquals(2, details.scheduleHistory.size)
        assertEquals(HabitScheduleType.DAILY, details.scheduleHistory[0].schedule.scheduleType)
        assertEquals(HabitScheduleType.WEEKLY, details.scheduleHistory[1].schedule.scheduleType)
    }

    @Test
    fun changeHabitSchedule_withDefaultEffectiveDay_appliesFromNextLocalDayAndPreservesHistory() = runTest {
        val today = java.time.LocalDate.now(java.time.ZoneId.systemDefault())
        val tomorrowEpochDay = today.plusDays(1).toEpochDay()
        val initialDaily = HabitSchedule(HabitScheduleType.DAILY, HabitSchedule.ALL_DAYS_MASK, 1)

        val habitId = habitRepository.createHabit(
            habit = Habit(
                title = "Journal",
                schedule = initialDaily,
                createdAtMillis = 1_000L,
                updatedAtMillis = 1_000L
            ),
            effectiveFromEpochDay = today.toEpochDay()
        )

        val weekly1 = HabitSchedule(
            HabitScheduleType.WEEKLY,
            HabitSchedule.maskFor(setOf(DayOfWeek.MONDAY)),
            dailyTarget = 2
        )
        val weekly2 = HabitSchedule(
            HabitScheduleType.WEEKLY,
            HabitSchedule.maskFor(setOf(DayOfWeek.TUESDAY)),
            dailyTarget = 3
        )

        habitRepository.changeHabitSchedule(habitId, weekly1, updatedAtMillis = 2_000L)
        habitRepository.changeHabitSchedule(habitId, weekly2, updatedAtMillis = 3_000L)

        val details = habitRepository.observeHabitDetails(habitId).first()!!
        assertEquals(weekly2, details.habit.schedule)
        assertEquals(3, details.scheduleHistory.size)
        assertEquals(today.toEpochDay(), details.scheduleHistory[0].effectiveFromEpochDay)
        assertEquals(tomorrowEpochDay, details.scheduleHistory[1].effectiveFromEpochDay)
        assertEquals(tomorrowEpochDay, details.scheduleHistory[2].effectiveFromEpochDay)
    }

    @Test
    fun archiveAndDeleteHabit_filtersArchivedAndCascadesChildRows() = runTest {
        val id = habitRepository.createHabit(
            habit = Habit(title = "Meditate", createdAtMillis = 1_000L, updatedAtMillis = 1_000L),
            effectiveFromEpochDay = 20_000L
        )
        habitRepository.recordCompletion(id, epochDay = 20_000L, completedCount = 1, completedAtMillis = 1_500L)

        habitRepository.setHabitArchived(id, isArchived = true, updatedAtMillis = 2_000L)
        assertTrue(habitRepository.observeActiveHabits().first().isEmpty())
        assertEquals(1, habitRepository.observeArchivedHabits().first().size)

        habitRepository.deleteHabit(id)
        assertNull(habitRepository.getHabitById(id))
        assertTrue(fakeCompletionDao.observeForHabit(id).first().isEmpty())
        assertTrue(fakeHistoryDao.observeForHabit(id).first().isEmpty())
    }

    @Test
    fun goalAndMilestones_reorderCompleteAndCascadeDelete() = runTest {
        val goalId = goalRepository.createGoal(
            Goal(
                title = "Launch V3",
                startEpochDay = 20_000L,
                targetEpochDay = 20_030L,
                createdAtMillis = 1_000L,
                updatedAtMillis = 1_000L
            )
        )
        val m1 = goalRepository.addMilestone(GoalMilestone(goalId = goalId, title = "Step A", sortOrder = 0))
        val m2 = goalRepository.addMilestone(GoalMilestone(goalId = goalId, title = "Step B", sortOrder = 1))

        goalRepository.reorderMilestones(goalId, listOf(m2, m1))
        goalRepository.setMilestoneCompleted(m2, isCompleted = true, completedAtMillis = 9_999L)

        val loaded = goalRepository.getGoalById(goalId)!!
        assertEquals(listOf("Step B", "Step A"), loaded.milestones.map { it.title })
        assertTrue(loaded.milestones[0].isCompleted)
        assertEquals(9_999L, loaded.milestones[0].completedAtMillis)

        goalRepository.deleteGoal(goalId)
        assertNull(goalRepository.getGoalById(goalId))
        assertTrue(fakeMilestoneDao.getForGoal(goalId).isEmpty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun createGoal_invalidProgressThrows() = runTest {
        goalRepository.createGoal(
            Goal(
                title = "Bad Progress",
                manualProgress = 120,
                startEpochDay = 100L,
                createdAtMillis = 1_000L,
                updatedAtMillis = 1_000L
            )
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun createGoal_targetBeforeStartThrows() = runTest {
        goalRepository.createGoal(
            Goal(
                title = "Bad Dates",
                startEpochDay = 200L,
                targetEpochDay = 100L,
                createdAtMillis = 1_000L,
                updatedAtMillis = 1_000L
            )
        )
    }

    @Test
    fun typeConverters_convertHabitAndGoalEnumsSafely() {
        val converters = TejasTypeConverters()
        assertEquals(HabitCategory.FITNESS, converters.toHabitCategory(converters.fromHabitCategory(HabitCategory.FITNESS)))
        assertEquals(HabitCategory.HEALTH, converters.toHabitCategory("UNKNOWN"))
        assertEquals(HabitScheduleType.WEEKLY, converters.toHabitScheduleType(converters.fromHabitScheduleType(HabitScheduleType.WEEKLY)))
        assertEquals(HabitScheduleType.DAILY, converters.toHabitScheduleType("UNKNOWN"))
        assertEquals(GoalCategory.FINANCE, converters.toGoalCategory(converters.fromGoalCategory(GoalCategory.FINANCE)))
        assertEquals(GoalCategory.PERSONAL, converters.toGoalCategory("UNKNOWN"))
        assertEquals(GoalStatus.PAUSED, converters.toGoalStatus(converters.fromGoalStatus(GoalStatus.PAUSED)))
        assertEquals(GoalStatus.ACTIVE, converters.toGoalStatus("UNKNOWN"))
        assertEquals(GoalProgressMode.MANUAL, converters.toGoalProgressMode(converters.fromGoalProgressMode(GoalProgressMode.MANUAL)))
        assertEquals(GoalProgressMode.MILESTONE, converters.toGoalProgressMode("UNKNOWN"))
    }

    private inner class FakeHabitDao : HabitDao {
        private var nextId = 1L
        private val items = MutableStateFlow<List<HabitEntity>>(emptyList())

        override fun observeActive(): Flow<List<HabitEntity>> =
            items.map { list -> list.filter { !it.isArchived } }

        override fun observeArchived(): Flow<List<HabitEntity>> =
            items.map { list -> list.filter { it.isArchived } }

        override fun observeById(habitId: Long): Flow<HabitEntity?> =
            items.map { list -> list.firstOrNull { it.id == habitId } }

        override suspend fun getById(habitId: Long): HabitEntity? =
            items.value.firstOrNull { it.id == habitId }

        override suspend fun insert(habit: HabitEntity): Long {
            val id = if (habit.id == 0L) nextId++ else habit.id
            items.value = items.value + habit.copy(id = id)
            return id
        }

        override suspend fun update(habit: HabitEntity) {
            items.value = items.value.map { if (it.id == habit.id) habit else it }
        }

        override suspend fun updateSchedule(
            habitId: Long,
            scheduleType: HabitScheduleType,
            weekdayMask: Int,
            dailyTarget: Int,
            updatedAtMillis: Long
        ) {
            items.value = items.value.map {
                if (it.id == habitId) {
                    it.copy(
                        scheduleType = scheduleType,
                        weekdayMask = weekdayMask,
                        dailyTarget = dailyTarget,
                        updatedAtMillis = updatedAtMillis
                    )
                } else {
                    it
                }
            }
        }

        override suspend fun setArchived(habitId: Long, isArchived: Boolean, updatedAtMillis: Long) {
            items.value = items.value.map {
                if (it.id == habitId) it.copy(isArchived = isArchived, updatedAtMillis = updatedAtMillis) else it
            }
        }

        override suspend fun deleteById(habitId: Long) {
            items.value = items.value.filterNot { it.id == habitId }
            fakeCompletionDao.deleteByHabitId(habitId)
            fakeHistoryDao.deleteByHabitId(habitId)
        }
    }

    private class FakeHabitCompletionDao : HabitCompletionDao {
        private var nextId = 1L
        private val items = MutableStateFlow<List<HabitCompletionEntity>>(emptyList())

        override fun observeForHabit(habitId: Long): Flow<List<HabitCompletionEntity>> =
            items.map { list -> list.filter { it.habitId == habitId }.sortedBy { it.epochDay } }

        override fun observeInRange(startEpochDay: Long, endEpochDay: Long): Flow<List<HabitCompletionEntity>> =
            items.map { list -> list.filter { it.epochDay in startEpochDay..endEpochDay } }

        override suspend fun getForHabitAndDay(habitId: Long, epochDay: Long): HabitCompletionEntity? =
            items.value.firstOrNull { it.habitId == habitId && it.epochDay == epochDay }

        override suspend fun insert(completion: HabitCompletionEntity): Long {
            check(items.value.none { it.habitId == completion.habitId && it.epochDay == completion.epochDay }) {
                "UNIQUE constraint failed on (habit_id, epoch_day)"
            }
            val id = nextId++
            items.value = items.value + completion.copy(id = id)
            return id
        }

        override suspend fun update(completion: HabitCompletionEntity) {
            items.value = items.value.map { if (it.id == completion.id) completion else it }
        }

        override suspend fun deleteForHabitAndDay(habitId: Long, epochDay: Long) {
            items.value = items.value.filterNot { it.habitId == habitId && it.epochDay == epochDay }
        }

        fun deleteByHabitId(habitId: Long) {
            items.value = items.value.filterNot { it.habitId == habitId }
        }
    }

    private class FakeHabitScheduleHistoryDao : HabitScheduleHistoryDao {
        private var nextId = 1L
        private val items = MutableStateFlow<List<HabitScheduleHistoryEntity>>(emptyList())

        override fun observeForHabit(habitId: Long): Flow<List<HabitScheduleHistoryEntity>> =
            items.map { list -> list.filter { it.habitId == habitId } }

        override fun observeAll(): Flow<List<HabitScheduleHistoryEntity>> = items

        override suspend fun getLatestForHabit(habitId: Long): HabitScheduleHistoryEntity? =
            items.value.filter { it.habitId == habitId }.lastOrNull()

        override suspend fun insert(history: HabitScheduleHistoryEntity): Long {
            val id = nextId++
            items.value = items.value + history.copy(id = id)
            return id
        }

        fun deleteByHabitId(habitId: Long) {
            items.value = items.value.filterNot { it.habitId == habitId }
        }
    }

    private class FakeGoalDao : GoalDao {
        private var nextId = 1L
        val goals = MutableStateFlow<List<GoalEntity>>(emptyList())
        val milestones = MutableStateFlow<List<GoalMilestoneEntity>>(emptyList())

        override fun observeAllWithMilestones(): Flow<List<GoalWithMilestonesRelation>> =
            combine(goals, milestones) { gList, mList ->
                gList.map { goal ->
                    GoalWithMilestonesRelation(goal, mList.filter { it.goalId == goal.id })
                }
            }

        override fun observeByIdWithMilestones(goalId: Long): Flow<GoalWithMilestonesRelation?> =
            observeAllWithMilestones().map { list -> list.firstOrNull { it.goal.id == goalId } }

        override suspend fun getByIdWithMilestones(goalId: Long): GoalWithMilestonesRelation? =
            goals.value.firstOrNull { it.id == goalId }?.let { goal ->
                GoalWithMilestonesRelation(goal, milestones.value.filter { it.goalId == goalId })
            }

        override suspend fun insert(goal: GoalEntity): Long {
            val id = nextId++
            goals.value = goals.value + goal.copy(id = id)
            return id
        }

        override suspend fun update(goal: GoalEntity) {
            goals.value = goals.value.map { if (it.id == goal.id) goal else it }
        }

        override suspend fun setStatus(goalId: Long, status: GoalStatus, updatedAtMillis: Long) {
            goals.value = goals.value.map {
                if (it.id == goalId) it.copy(status = status, updatedAtMillis = updatedAtMillis) else it
            }
        }

        override suspend fun deleteById(goalId: Long) {
            goals.value = goals.value.filterNot { it.id == goalId }
            milestones.value = milestones.value.filterNot { it.goalId == goalId }
        }
    }

    private class FakeGoalMilestoneDao(
        private val goalDao: FakeGoalDao
    ) : GoalMilestoneDao {
        private var nextId = 1L

        override suspend fun getForGoal(goalId: Long): List<GoalMilestoneEntity> =
            goalDao.milestones.value.filter { it.goalId == goalId }

        override suspend fun insert(milestone: GoalMilestoneEntity): Long {
            val id = nextId++
            goalDao.milestones.value = goalDao.milestones.value + milestone.copy(id = id)
            return id
        }

        override suspend fun update(milestone: GoalMilestoneEntity) {
            goalDao.milestones.value = goalDao.milestones.value.map {
                if (it.id == milestone.id) milestone else it
            }
        }

        override suspend fun updateSortOrder(goalId: Long, milestoneId: Long, sortOrder: Int) {
            goalDao.milestones.value = goalDao.milestones.value.map {
                if (it.id == milestoneId && it.goalId == goalId) it.copy(sortOrder = sortOrder) else it
            }
        }

        override suspend fun setCompleted(milestoneId: Long, isCompleted: Boolean, completedAtMillis: Long?) {
            goalDao.milestones.value = goalDao.milestones.value.map {
                if (it.id == milestoneId) {
                    it.copy(isCompleted = isCompleted, completedAtMillis = completedAtMillis)
                } else {
                    it
                }
            }
        }

        override suspend fun deleteById(milestoneId: Long) {
            goalDao.milestones.value = goalDao.milestones.value.filterNot { it.id == milestoneId }
        }
    }
}

