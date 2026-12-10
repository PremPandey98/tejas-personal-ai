package com.prem.tejas.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.prem.tejas.data.local.entity.HabitCompletionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitCompletionDao {

    @Query(
        """
        SELECT * FROM habit_completions
        WHERE habit_id = :habitId
        ORDER BY epoch_day ASC, id ASC
        """
    )
    fun observeForHabit(habitId: Long): Flow<List<HabitCompletionEntity>>

    @Query(
        """
        SELECT * FROM habit_completions
        WHERE epoch_day >= :startEpochDay AND epoch_day <= :endEpochDay
        ORDER BY epoch_day ASC, id ASC
        """
    )
    fun observeInRange(
        startEpochDay: Long,
        endEpochDay: Long
    ): Flow<List<HabitCompletionEntity>>

    @Query(
        """
        SELECT * FROM habit_completions
        WHERE habit_id = :habitId AND epoch_day = :epochDay
        LIMIT 1
        """
    )
    suspend fun getForHabitAndDay(habitId: Long, epochDay: Long): HabitCompletionEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(completion: HabitCompletionEntity): Long

    @Update
    suspend fun update(completion: HabitCompletionEntity)

    @Query("DELETE FROM habit_completions WHERE habit_id = :habitId AND epoch_day = :epochDay")
    suspend fun deleteForHabitAndDay(habitId: Long, epochDay: Long)
}

