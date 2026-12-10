package com.prem.tejas.domain.repository

import com.prem.tejas.domain.model.Goal
import com.prem.tejas.domain.model.GoalMilestone
import com.prem.tejas.domain.model.GoalStatus
import com.prem.tejas.domain.model.GoalWithMilestones
import kotlinx.coroutines.flow.Flow

interface GoalRepository {
    fun observeGoals(): Flow<List<GoalWithMilestones>>
    fun observeGoal(goalId: Long): Flow<GoalWithMilestones?>

    suspend fun getGoalById(goalId: Long): GoalWithMilestones?
    suspend fun createGoal(goal: Goal): Long
    suspend fun updateGoal(goal: Goal)
    suspend fun setGoalStatus(
        goalId: Long,
        status: GoalStatus,
        updatedAtMillis: Long = System.currentTimeMillis()
    )
    suspend fun deleteGoal(goalId: Long)

    suspend fun addMilestone(milestone: GoalMilestone): Long
    suspend fun updateMilestone(milestone: GoalMilestone)
    suspend fun reorderMilestones(goalId: Long, orderedMilestoneIds: List<Long>)
    suspend fun setMilestoneCompleted(
        milestoneId: Long,
        isCompleted: Boolean,
        completedAtMillis: Long? = if (isCompleted) System.currentTimeMillis() else null
    )
    suspend fun deleteMilestone(milestoneId: Long)
}

