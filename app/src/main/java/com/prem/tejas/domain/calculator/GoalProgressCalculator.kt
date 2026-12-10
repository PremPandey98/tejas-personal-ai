package com.prem.tejas.domain.calculator

import com.prem.tejas.domain.model.Goal
import com.prem.tejas.domain.model.GoalMilestone
import com.prem.tejas.domain.model.GoalProgressMode
import com.prem.tejas.domain.model.GoalStatus
import java.time.LocalDate
import java.time.ZoneId

data class GoalProgressSummary(
    val progressPercent: Int,
    val remainingPercent: Int,
    val completedMilestones: Int,
    val totalMilestones: Int,
    val isOverdue: Boolean
)

/**
 * Pure calculator for Goal progress and deadline status.
 *
 * - In [GoalProgressMode.MILESTONE], calculates `(completedMilestones * 100) / totalMilestones`,
 *   returning `0` when no milestones exist.
 * - In [GoalProgressMode.MANUAL], validates and clamps [Goal.manualProgress] to `0..100`.
 * - [GoalProgressSummary.isOverdue] evaluates whether `todayEpochDay > targetEpochDay` for active
 *   goals without mutating [Goal.status].
 */
object GoalProgressCalculator {

    fun calculateProgress(
        goal: Goal,
        milestones: List<GoalMilestone>,
        todayEpochDay: Long = LocalDate.now(ZoneId.systemDefault()).toEpochDay()
    ): GoalProgressSummary {
        val totalMilestones = milestones.size
        val completedMilestones = milestones.count { it.isCompleted }

        val progressPercent = when (goal.progressMode) {
            GoalProgressMode.MILESTONE -> {
                if (totalMilestones == 0) 0 else (completedMilestones * 100) / totalMilestones
            }
            GoalProgressMode.MANUAL -> {
                goal.manualProgress.coerceIn(0, 100)
            }
        }

        val remainingPercent = (100 - progressPercent).coerceIn(0, 100)
        val targetDay = goal.targetEpochDay
        val isOverdue = goal.status == GoalStatus.ACTIVE &&
            targetDay != null &&
            todayEpochDay > targetDay

        return GoalProgressSummary(
            progressPercent = progressPercent,
            remainingPercent = remainingPercent,
            completedMilestones = completedMilestones,
            totalMilestones = totalMilestones,
            isOverdue = isOverdue
        )
    }
}

