package com.prem.tejas.domain.repository

import com.prem.tejas.domain.model.Habit
import com.prem.tejas.domain.model.HabitCompletion
import com.prem.tejas.domain.model.HabitDetails
import com.prem.tejas.domain.model.HabitSchedule
import com.prem.tejas.domain.model.HabitScheduleHistory
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.ZoneId

interface HabitRepository {
    fun observeActiveHabits(): Flow<List<Habit>>
    fun observeArchivedHabits(): Flow<List<Habit>>
    fun observeHabitDetails(habitId: Long): Flow<HabitDetails?>
    fun observeCompletionsInRange(
        startEpochDay: Long,
        endEpochDay: Long
    ): Flow<List<HabitCompletion>>
    fun observeAllScheduleHistory(): Flow<List<HabitScheduleHistory>>

    suspend fun getHabitById(habitId: Long): Habit?

    suspend fun createHabit(
        habit: Habit,
        effectiveFromEpochDay: Long = LocalDate.now(ZoneId.systemDefault()).toEpochDay()
    ): Long

    suspend fun updateHabit(habit: Habit)

    suspend fun changeHabitSchedule(
        habitId: Long,
        newSchedule: HabitSchedule,
        effectiveFromEpochDay: Long = LocalDate.now(ZoneId.systemDefault()).plusDays(1).toEpochDay(),
        updatedAtMillis: Long = System.currentTimeMillis()
    )

    suspend fun setHabitArchived(
        habitId: Long,
        isArchived: Boolean,
        updatedAtMillis: Long = System.currentTimeMillis()
    )

    suspend fun deleteHabit(habitId: Long)

    suspend fun recordCompletion(
        habitId: Long,
        epochDay: Long,
        completedCount: Int,
        completedAtMillis: Long = System.currentTimeMillis()
    )

    suspend fun incrementCompletion(
        habitId: Long,
        epochDay: Long,
        completedAtMillis: Long = System.currentTimeMillis()
    )

    suspend fun removeCompletion(habitId: Long, epochDay: Long)
}

