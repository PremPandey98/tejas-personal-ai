package com.prem.tejas.domain.calculator

import com.prem.tejas.domain.model.Goal
import com.prem.tejas.domain.model.GoalCategory
import com.prem.tejas.domain.model.GoalMilestone
import com.prem.tejas.domain.model.GoalProgressMode
import com.prem.tejas.domain.model.GoalStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoalProgressCalculatorTest {

    @Test
    fun milestoneMode_zeroMilestones_returnsZeroWithoutDivisionError() {
        val goal = sampleGoal(progressMode = GoalProgressMode.MILESTONE)
        val summary = GoalProgressCalculator.calculateProgress(
            goal = goal,
            milestones = emptyList(),
            todayEpochDay = 100L
        )
        assertEquals(0, summary.progressPercent)
        assertEquals(100, summary.remainingPercent)
        assertEquals(0, summary.completedMilestones)
        assertEquals(0, summary.totalMilestones)
    }

    @Test
    fun milestoneMode_partialAndCompleteMilestones_calculatesExactPercent() {
        val goal = sampleGoal(progressMode = GoalProgressMode.MILESTONE)
        val milestones = listOf(
            GoalMilestone(id = 1L, goalId = 1L, title = "M1", isCompleted = true, sortOrder = 0),
            GoalMilestone(id = 2L, goalId = 1L, title = "M2", isCompleted = false, sortOrder = 1),
            GoalMilestone(id = 3L, goalId = 1L, title = "M3", isCompleted = true, sortOrder = 2)
        )
        val partial = GoalProgressCalculator.calculateProgress(goal, milestones, todayEpochDay = 100L)
        assertEquals(66, partial.progressPercent)
        assertEquals(34, partial.remainingPercent)
        assertEquals(2, partial.completedMilestones)
        assertEquals(3, partial.totalMilestones)

        val allDone = GoalProgressCalculator.calculateProgress(
            goal,
            milestones.map { it.copy(isCompleted = true) },
            todayEpochDay = 100L
        )
        assertEquals(100, allDone.progressPercent)
        assertEquals(0, allDone.remainingPercent)
    }

    @Test
    fun manualMode_clampsProgressBetweenZeroAndHundred() {
        val belowZero = sampleGoal(progressMode = GoalProgressMode.MANUAL, manualProgress = -20)
        val normal = sampleGoal(progressMode = GoalProgressMode.MANUAL, manualProgress = 42)
        val aboveHundred = sampleGoal(progressMode = GoalProgressMode.MANUAL, manualProgress = 140)

        assertEquals(0, GoalProgressCalculator.calculateProgress(belowZero, emptyList(), 100L).progressPercent)
        assertEquals(42, GoalProgressCalculator.calculateProgress(normal, emptyList(), 100L).progressPercent)
        assertEquals(58, GoalProgressCalculator.calculateProgress(normal, emptyList(), 100L).remainingPercent)
        assertEquals(100, GoalProgressCalculator.calculateProgress(aboveHundred, emptyList(), 100L).progressPercent)
    }

    @Test
    fun deadlineCalculation_flagsOnlyActivePastDeadlineWithoutMutatingStatus() {
        val activePast = sampleGoal(status = GoalStatus.ACTIVE, targetEpochDay = 105L)
        val activeOnDeadline = sampleGoal(status = GoalStatus.ACTIVE, targetEpochDay = 106L)
        val pausedPast = sampleGoal(status = GoalStatus.PAUSED, targetEpochDay = 105L)
        val completedPast = sampleGoal(status = GoalStatus.COMPLETED, targetEpochDay = 105L)
        val noDeadline = sampleGoal(status = GoalStatus.ACTIVE, targetEpochDay = null)

        assertTrue(GoalProgressCalculator.calculateProgress(activePast, emptyList(), 106L).isOverdue)
        assertFalse(GoalProgressCalculator.calculateProgress(activeOnDeadline, emptyList(), 106L).isOverdue)
        assertFalse(GoalProgressCalculator.calculateProgress(pausedPast, emptyList(), 106L).isOverdue)
        assertFalse(GoalProgressCalculator.calculateProgress(completedPast, emptyList(), 106L).isOverdue)
        assertFalse(GoalProgressCalculator.calculateProgress(noDeadline, emptyList(), 106L).isOverdue)
        assertEquals(GoalStatus.ACTIVE, activePast.status)
    }

    private fun sampleGoal(
        progressMode: GoalProgressMode = GoalProgressMode.MILESTONE,
        manualProgress: Int = 0,
        status: GoalStatus = GoalStatus.ACTIVE,
        targetEpochDay: Long? = 200L
    ) = Goal(
        id = 1L,
        title = "Ship TEJAS 2.5",
        category = GoalCategory.LEARNING,
        status = status,
        progressMode = progressMode,
        manualProgress = manualProgress,
        startEpochDay = 100L,
        targetEpochDay = targetEpochDay,
        createdAtMillis = 1_000L,
        updatedAtMillis = 1_000L
    )
}

