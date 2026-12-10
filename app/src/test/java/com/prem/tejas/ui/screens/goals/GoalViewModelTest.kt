package com.prem.tejas.ui.screens.goals

import com.prem.tejas.domain.model.Goal
import com.prem.tejas.domain.model.GoalCategory
import com.prem.tejas.domain.model.GoalMilestone
import com.prem.tejas.domain.model.GoalProgressMode
import com.prem.tejas.domain.model.GoalStatus
import com.prem.tejas.domain.model.GoalWithMilestones
import com.prem.tejas.domain.repository.GoalRepository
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
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class GoalViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRepository: FakeGoalRepository
    private lateinit var viewModel: GoalViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeRepository = FakeGoalRepository()
        viewModel = GoalViewModel(fakeRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialState_isLoadingThenEmptyWhenNoGoals() = runTest {
        assertTrue(viewModel.uiState.value.isLoading)

        val job = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertTrue(state.allGoals.isEmpty())
        assertTrue(state.visibleGoals.isEmpty())
        assertEquals(0, state.totalGoalsCount)
        assertEquals(0, state.averageProgressPercent)
        job.cancel()
    }

    @Test
    fun createGoal_validatesTitleAndDatesThenPersists() = runTest {
        val job = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        viewModel.openCreateGoal()
        viewModel.onGoalTitleChanged("   ")
        viewModel.saveGoal()
        advanceUntilIdle()

        assertNotNull(viewModel.uiState.value.editorState?.titleError)
        assertTrue(fakeRepository.goals.value.isEmpty())

        val today = LocalDate.now(ZoneId.systemDefault()).toEpochDay()
        viewModel.onGoalTitleChanged("Launch TEJAS")
        viewModel.onGoalStartEpochDayChanged(today)
        viewModel.onGoalTargetEpochDayChanged(today - 1)
        viewModel.saveGoal()
        advanceUntilIdle()

        assertNotNull(viewModel.uiState.value.editorState?.dateError)
        assertTrue(fakeRepository.goals.value.isEmpty())

        viewModel.onGoalDescriptionChanged("Ship milestone 2.5D")
        viewModel.onGoalCategoryChanged(GoalCategory.CAREER)
        viewModel.onGoalTargetEpochDayChanged(today + 14)
        viewModel.saveGoal()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNull(state.editorState)
        assertEquals(1, state.totalGoalsCount)
        assertEquals(1, state.activeGoalsCount)
        assertEquals("Launch TEJAS", state.allGoals.first().goal.title)
        assertEquals(GoalCategory.CAREER, state.allGoals.first().goal.category)
        job.cancel()
    }

    @Test
    fun updateGoal_editsExistingGoal() = runTest {
        val job = launch { viewModel.uiState.collect() }
        val today = LocalDate.now(ZoneId.systemDefault()).toEpochDay()
        val id = fakeRepository.createGoal(
            Goal(
                title = "Old Title",
                startEpochDay = today,
                targetEpochDay = today + 10,
                createdAtMillis = 100L,
                updatedAtMillis = 100L
            )
        )
        advanceUntilIdle()

        val created = viewModel.uiState.value.allGoals.first { it.goal.id == id }.goal
        viewModel.openEditGoal(created)
        viewModel.onGoalTitleChanged("Updated Title")
        viewModel.onGoalCategoryChanged(GoalCategory.LEARNING)
        viewModel.saveGoal()
        advanceUntilIdle()

        val updated = viewModel.uiState.value.allGoals.first().goal
        assertEquals("Updated Title", updated.title)
        assertEquals(GoalCategory.LEARNING, updated.category)
        job.cancel()
    }

    @Test
    fun completeReopenAndPauseGoal_updatesStatusAndCounts() = runTest {
        val job = launch { viewModel.uiState.collect() }
        val today = LocalDate.now(ZoneId.systemDefault()).toEpochDay()
        fakeRepository.createGoal(
            Goal(
                title = "Fitness Goal",
                startEpochDay = today,
                targetEpochDay = today + 7,
                createdAtMillis = 100L,
                updatedAtMillis = 100L
            )
        )
        advanceUntilIdle()

        val goal = viewModel.uiState.value.allGoals.first().goal
        viewModel.onMarkGoalCompleted(goal)
        advanceUntilIdle()
        assertEquals(GoalStatus.COMPLETED, viewModel.uiState.value.allGoals.first().goal.status)
        assertEquals(1, viewModel.uiState.value.completedGoalsCount)
        assertEquals(0, viewModel.uiState.value.activeGoalsCount)

        viewModel.onTogglePauseGoal(viewModel.uiState.value.allGoals.first().goal)
        advanceUntilIdle()
        assertEquals(GoalStatus.PAUSED, viewModel.uiState.value.allGoals.first().goal.status)

        viewModel.onReopenGoal(viewModel.uiState.value.allGoals.first().goal)
        advanceUntilIdle()
        assertEquals(GoalStatus.ACTIVE, viewModel.uiState.value.allGoals.first().goal.status)
        assertEquals(1, viewModel.uiState.value.activeGoalsCount)
        job.cancel()
    }

    @Test
    fun milestoneLifecycle_updatesProgressAndPreventsDuplicates() = runTest {
        val job = launch { viewModel.uiState.collect() }
        val today = LocalDate.now(ZoneId.systemDefault()).toEpochDay()
        val goalId = fakeRepository.createGoal(
            Goal(
                title = "Read 2 Books",
                progressMode = GoalProgressMode.MILESTONE,
                startEpochDay = today,
                targetEpochDay = today + 20,
                createdAtMillis = 100L,
                updatedAtMillis = 100L
            )
        )
        advanceUntilIdle()

        viewModel.openGoalDetails(goalId)
        viewModel.openAddMilestone(goalId)
        viewModel.onMilestoneTitleChanged("Book 1")
        viewModel.saveMilestone()
        advanceUntilIdle()

        // Duplicate prevention
        viewModel.openAddMilestone(goalId)
        viewModel.onMilestoneTitleChanged("book 1")
        viewModel.saveMilestone()
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.milestoneEditorState?.titleError)
        viewModel.dismissMilestoneEditor()

        // Second milestone
        viewModel.openAddMilestone(goalId)
        viewModel.onMilestoneTitleChanged("Book 2")
        viewModel.saveMilestone()
        advanceUntilIdle()

        var selected = viewModel.uiState.value.selectedGoal!!
        assertEquals(2, selected.milestones.size)
        assertEquals(0, selected.progress.progressPercent)

        // Complete first milestone -> 50%
        viewModel.onToggleMilestoneCompleted(selected.milestones.first())
        advanceUntilIdle()
        selected = viewModel.uiState.value.selectedGoal!!
        assertEquals(50, selected.progress.progressPercent)
        assertEquals(1, selected.progress.completedMilestones)

        // Edit second milestone
        val second = selected.milestones[1]
        viewModel.openEditMilestone(second)
        viewModel.onMilestoneTitleChanged("Book 2 Revised")
        viewModel.saveMilestone()
        advanceUntilIdle()
        assertEquals("Book 2 Revised", viewModel.uiState.value.selectedGoal!!.milestones[1].title)

        // Delete second milestone -> 100% (1/1)
        viewModel.requestDeleteMilestone(viewModel.uiState.value.selectedGoal!!.milestones[1])
        viewModel.confirmDeleteMilestone()
        advanceUntilIdle()
        selected = viewModel.uiState.value.selectedGoal!!
        assertEquals(1, selected.milestones.size)
        assertEquals(100, selected.progress.progressPercent)
        job.cancel()
    }

    @Test
    fun deleteGoal_removesGoalAndMilestones() = runTest {
        val job = launch { viewModel.uiState.collect() }
        val today = LocalDate.now(ZoneId.systemDefault()).toEpochDay()
        val goalId = fakeRepository.createGoal(
            Goal(
                title = "Temp Goal",
                startEpochDay = today,
                createdAtMillis = 100L,
                updatedAtMillis = 100L
            )
        )
        fakeRepository.addMilestone(GoalMilestone(goalId = goalId, title = "Step 1"))
        advanceUntilIdle()

        val goal = viewModel.uiState.value.allGoals.first().goal
        viewModel.openGoalDetails(goalId)
        viewModel.requestDeleteGoal(goal)
        viewModel.confirmDeleteGoal()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.allGoals.isEmpty())
        assertNull(viewModel.uiState.value.selectedGoal)
        assertTrue(fakeRepository.milestones.value.isEmpty())
        job.cancel()
    }

    @Test
    fun overdueAndUpcomingMetrics_reflectPersistedGoals() = runTest {
        val job = launch { viewModel.uiState.collect() }
        val today = LocalDate.now(ZoneId.systemDefault()).toEpochDay()
        fakeRepository.createGoal(
            Goal(
                title = "Overdue Goal",
                startEpochDay = today - 10,
                targetEpochDay = today - 1,
                createdAtMillis = 100L,
                updatedAtMillis = 100L
            )
        )
        fakeRepository.createGoal(
            Goal(
                title = "Upcoming Goal",
                startEpochDay = today,
                targetEpochDay = today + 5,
                createdAtMillis = 200L,
                updatedAtMillis = 200L
            )
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(1, state.overdueGoalsCount)
        assertEquals("Upcoming Goal", state.upcomingTargetGoal?.goal?.title)
        job.cancel()
    }

    @Test
    fun repositoryError_surfacesErrorMessage() = runTest {
        val failingRepo = FakeGoalRepository(throwOnObserve = true)
        val failingVm = GoalViewModel(failingRepo)
        val job = launch { failingVm.uiState.collect() }
        advanceUntilIdle()

        assertEquals("Goal DB error", failingVm.uiState.value.errorMessage)
        job.cancel()
    }

    private class FakeGoalRepository(
        private val throwOnObserve: Boolean = false
    ) : GoalRepository {
        val goals = MutableStateFlow<List<Goal>>(emptyList())
        val milestones = MutableStateFlow<List<GoalMilestone>>(emptyList())
        private var nextGoalId = 1L
        private var nextMilestoneId = 1L

        override fun observeGoals(): Flow<List<GoalWithMilestones>> {
            if (throwOnObserve) {
                return flow { throw IllegalStateException("Goal DB error") }
            }
            return combine(goals, milestones) { goalList, milestoneList ->
                val byGoal = milestoneList.groupBy { it.goalId }
                goalList.map { g -> GoalWithMilestones(g, byGoal[g.id].orEmpty()) }
            }
        }

        override fun observeGoal(goalId: Long): Flow<GoalWithMilestones?> =
            observeGoals().map { list -> list.firstOrNull { it.goal.id == goalId } }

        override suspend fun getGoalById(goalId: Long): GoalWithMilestones? {
            val g = goals.value.firstOrNull { it.id == goalId } ?: return null
            return GoalWithMilestones(g, milestones.value.filter { it.goalId == goalId })
        }

        override suspend fun createGoal(goal: Goal): Long {
            val id = nextGoalId++
            goals.value = goals.value + goal.copy(id = id)
            return id
        }

        override suspend fun updateGoal(goal: Goal) {
            goals.value = goals.value.map { if (it.id == goal.id) goal else it }
        }

        override suspend fun setGoalStatus(goalId: Long, status: GoalStatus, updatedAtMillis: Long) {
            goals.value = goals.value.map {
                if (it.id == goalId) it.copy(status = status, updatedAtMillis = updatedAtMillis) else it
            }
        }

        override suspend fun deleteGoal(goalId: Long) {
            goals.value = goals.value.filterNot { it.id == goalId }
            milestones.value = milestones.value.filterNot { it.goalId == goalId }
        }

        override suspend fun addMilestone(milestone: GoalMilestone): Long {
            val id = nextMilestoneId++
            milestones.value = milestones.value + milestone.copy(id = id)
            return id
        }

        override suspend fun updateMilestone(milestone: GoalMilestone) {
            milestones.value = milestones.value.map { if (it.id == milestone.id) milestone else it }
        }

        override suspend fun reorderMilestones(goalId: Long, orderedMilestoneIds: List<Long>) {
            val orderMap = orderedMilestoneIds.withIndex().associate { it.value to it.index }
            milestones.value = milestones.value.map { m ->
                if (m.goalId == goalId) m.copy(sortOrder = orderMap[m.id] ?: m.sortOrder) else m
            }
        }

        override suspend fun setMilestoneCompleted(
            milestoneId: Long,
            isCompleted: Boolean,
            completedAtMillis: Long?
        ) {
            milestones.value = milestones.value.map {
                if (it.id == milestoneId) {
                    it.copy(isCompleted = isCompleted, completedAtMillis = completedAtMillis)
                } else {
                    it
                }
            }
            // Trigger goals emission so observeGoals() re-emits
            goals.value = goals.value.toList()
        }

        override suspend fun deleteMilestone(milestoneId: Long) {
            milestones.value = milestones.value.filterNot { it.id == milestoneId }
            goals.value = goals.value.toList()
        }
    }
}

