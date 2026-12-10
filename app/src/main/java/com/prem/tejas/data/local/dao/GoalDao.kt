package com.prem.tejas.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.prem.tejas.data.local.entity.GoalEntity
import com.prem.tejas.data.local.entity.GoalWithMilestonesRelation
import com.prem.tejas.domain.model.GoalStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface GoalDao {

    @Transaction
    @Query("SELECT * FROM goals ORDER BY created_at_millis DESC, id ASC")
    fun observeAllWithMilestones(): Flow<List<GoalWithMilestonesRelation>>

    @Transaction
    @Query("SELECT * FROM goals WHERE id = :goalId LIMIT 1")
    fun observeByIdWithMilestones(goalId: Long): Flow<GoalWithMilestonesRelation?>

    @Transaction
    @Query("SELECT * FROM goals WHERE id = :goalId LIMIT 1")
    suspend fun getByIdWithMilestones(goalId: Long): GoalWithMilestonesRelation?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(goal: GoalEntity): Long

    @Update
    suspend fun update(goal: GoalEntity)

    @Query("UPDATE goals SET status = :status, updated_at_millis = :updatedAtMillis WHERE id = :goalId")
    suspend fun setStatus(goalId: Long, status: GoalStatus, updatedAtMillis: Long)

    @Query("DELETE FROM goals WHERE id = :goalId")
    suspend fun deleteById(goalId: Long)
}

