package com.prem.tejas.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.prem.tejas.data.local.entity.GoalMilestoneEntity

@Dao
interface GoalMilestoneDao {

    @Query("SELECT * FROM goal_milestones WHERE goal_id = :goalId ORDER BY sort_order ASC, id ASC")
    suspend fun getForGoal(goalId: Long): List<GoalMilestoneEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(milestone: GoalMilestoneEntity): Long

    @Update
    suspend fun update(milestone: GoalMilestoneEntity)

    @Query("UPDATE goal_milestones SET sort_order = :sortOrder WHERE id = :milestoneId AND goal_id = :goalId")
    suspend fun updateSortOrder(goalId: Long, milestoneId: Long, sortOrder: Int)

    @Query("UPDATE goal_milestones SET is_completed = :isCompleted, completed_at_millis = :completedAtMillis WHERE id = :milestoneId")
    suspend fun setCompleted(milestoneId: Long, isCompleted: Boolean, completedAtMillis: Long?)

    @Query("DELETE FROM goal_milestones WHERE id = :milestoneId")
    suspend fun deleteById(milestoneId: Long)
}

