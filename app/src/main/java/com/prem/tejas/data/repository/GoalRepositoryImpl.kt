package com.prem.tejas.data.repository

import com.prem.tejas.core.common.IoDispatcher
import com.prem.tejas.data.local.DatabaseTransactionRunner
import com.prem.tejas.data.local.dao.GoalDao
import com.prem.tejas.data.local.dao.GoalMilestoneDao
import com.prem.tejas.data.mapper.toDomain
import com.prem.tejas.data.mapper.toEntity
import com.prem.tejas.domain.model.Goal
import com.prem.tejas.domain.model.GoalMilestone
import com.prem.tejas.domain.model.GoalStatus
import com.prem.tejas.domain.model.GoalWithMilestones
import com.prem.tejas.domain.repository.GoalRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject

class GoalRepositoryImpl @Inject constructor(
    private val goalDao: GoalDao,
    private val goalMilestoneDao: GoalMilestoneDao,
    private val transactionRunner: DatabaseTransactionRunner,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : GoalRepository {

    override fun observeGoals(): Flow<List<GoalWithMilestones>> =
        goalDao.observeAllWithMilestones().map { list -> list.map { it.toDomain() } }

    override fun observeGoal(goalId: Long): Flow<GoalWithMilestones?> {
        require(goalId > 0L) { "goalId must be positive" }
        return goalDao.observeByIdWithMilestones(goalId).map { it?.toDomain() }
    }

    override suspend fun getGoalById(goalId: Long): GoalWithMilestones? = withContext(ioDispatcher) {
        require(goalId > 0L) { "goalId must be positive" }
        goalDao.getByIdWithMilestones(goalId)?.toDomain()
    }

    override suspend fun createGoal(goal: Goal): Long = withContext(ioDispatcher) {
        require(goal.id >= 0L) { "Goal id cannot be negative" }
        validateGoal(goal)
        goalDao.insert(goal.toEntity())
    }

    override suspend fun updateGoal(goal: Goal) = withContext(ioDispatcher) {
        require(goal.id > 0L) { "Goal id must be positive for update" }
        validateGoal(goal)
        goalDao.update(goal.toEntity())
    }

    override suspend fun setGoalStatus(
        goalId: Long,
        status: GoalStatus,
        updatedAtMillis: Long
    ) = withContext(ioDispatcher) {
        require(goalId > 0L) { "goalId must be positive" }
        goalDao.setStatus(goalId, status, updatedAtMillis)
    }

    override suspend fun deleteGoal(goalId: Long) = withContext(ioDispatcher) {
        require(goalId > 0L) { "goalId must be positive" }
        goalDao.deleteById(goalId)
    }

    override suspend fun addMilestone(milestone: GoalMilestone): Long = withContext(ioDispatcher) {
        require(milestone.id >= 0L) { "Milestone id cannot be negative" }
        validateMilestone(milestone)
        goalMilestoneDao.insert(milestone.toEntity())
    }

    override suspend fun updateMilestone(milestone: GoalMilestone) = withContext(ioDispatcher) {
        require(milestone.id > 0L) { "Milestone id must be positive for update" }
        validateMilestone(milestone)
        goalMilestoneDao.update(milestone.toEntity())
    }

    override suspend fun reorderMilestones(
        goalId: Long,
        orderedMilestoneIds: List<Long>
    ) = withContext(ioDispatcher) {
        require(goalId > 0L) { "goalId must be positive" }
        transactionRunner.runInTransaction {
            orderedMilestoneIds.forEachIndexed { index, milestoneId ->
                goalMilestoneDao.updateSortOrder(
                    goalId = goalId,
                    milestoneId = milestoneId,
                    sortOrder = index
                )
            }
        }
    }

    override suspend fun setMilestoneCompleted(
        milestoneId: Long,
        isCompleted: Boolean,
        completedAtMillis: Long?
    ) = withContext(ioDispatcher) {
        require(milestoneId > 0L) { "milestoneId must be positive" }
        val timestamp = if (isCompleted) (completedAtMillis ?: System.currentTimeMillis()) else null
        goalMilestoneDao.setCompleted(
            milestoneId = milestoneId,
            isCompleted = isCompleted,
            completedAtMillis = timestamp
        )
    }

    override suspend fun deleteMilestone(milestoneId: Long) = withContext(ioDispatcher) {
        require(milestoneId > 0L) { "milestoneId must be positive" }
        goalMilestoneDao.deleteById(milestoneId)
    }

    private fun validateGoal(goal: Goal) {
        require(goal.title.isNotBlank()) { "Goal title cannot be blank" }
        require(goal.manualProgress in 0..100) {
            "manualProgress (${goal.manualProgress}) must be in 0..100"
        }
        val target = goal.targetEpochDay
        if (target != null) {
            require(target >= goal.startEpochDay) {
                "targetEpochDay ($target) must be >= startEpochDay (${goal.startEpochDay})"
            }
        }
    }

    private fun validateMilestone(milestone: GoalMilestone) {
        require(milestone.goalId > 0L) { "Milestone goalId must be positive" }
        require(milestone.title.isNotBlank()) { "Milestone title cannot be blank" }
        require(milestone.sortOrder >= 0) { "Milestone sortOrder cannot be negative" }
    }
}

