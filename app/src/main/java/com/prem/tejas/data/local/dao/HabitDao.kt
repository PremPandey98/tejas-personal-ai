package com.prem.tejas.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.prem.tejas.data.local.entity.HabitEntity
import com.prem.tejas.domain.model.HabitScheduleType
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitDao {

    @Query("SELECT * FROM habits WHERE is_archived = 0 ORDER BY created_at_millis ASC, id ASC")
    fun observeActive(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habits WHERE is_archived = 1 ORDER BY updated_at_millis DESC, id ASC")
    fun observeArchived(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habits WHERE id = :habitId LIMIT 1")
    fun observeById(habitId: Long): Flow<HabitEntity?>

    @Query("SELECT * FROM habits WHERE id = :habitId LIMIT 1")
    suspend fun getById(habitId: Long): HabitEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(habit: HabitEntity): Long

    @Update
    suspend fun update(habit: HabitEntity)

    @Query(
        """
        UPDATE habits
        SET schedule_type = :scheduleType,
            weekday_mask = :weekdayMask,
            daily_target = :dailyTarget,
            updated_at_millis = :updatedAtMillis
        WHERE id = :habitId
        """
    )
    suspend fun updateSchedule(
        habitId: Long,
        scheduleType: HabitScheduleType,
        weekdayMask: Int,
        dailyTarget: Int,
        updatedAtMillis: Long
    )

    @Query("UPDATE habits SET is_archived = :isArchived, updated_at_millis = :updatedAtMillis WHERE id = :habitId")
    suspend fun setArchived(habitId: Long, isArchived: Boolean, updatedAtMillis: Long)

    @Query("DELETE FROM habits WHERE id = :habitId")
    suspend fun deleteById(habitId: Long)
}

