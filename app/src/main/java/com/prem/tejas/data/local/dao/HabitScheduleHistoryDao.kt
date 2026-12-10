package com.prem.tejas.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.prem.tejas.data.local.entity.HabitScheduleHistoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitScheduleHistoryDao {

    @Query(
        """
        SELECT * FROM habit_schedule_history
        WHERE habit_id = :habitId
        ORDER BY effective_from_epoch_day ASC, recorded_at_millis ASC, id ASC
        """
    )
    fun observeForHabit(habitId: Long): Flow<List<HabitScheduleHistoryEntity>>

    @Query(
        """
        SELECT * FROM habit_schedule_history
        ORDER BY habit_id ASC, effective_from_epoch_day ASC, recorded_at_millis ASC, id ASC
        """
    )
    fun observeAll(): Flow<List<HabitScheduleHistoryEntity>>

    @Query(
        """
        SELECT * FROM habit_schedule_history
        WHERE habit_id = :habitId
        ORDER BY effective_from_epoch_day DESC, recorded_at_millis DESC, id DESC
        LIMIT 1
        """
    )
    suspend fun getLatestForHabit(habitId: Long): HabitScheduleHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(history: HabitScheduleHistoryEntity): Long
}

