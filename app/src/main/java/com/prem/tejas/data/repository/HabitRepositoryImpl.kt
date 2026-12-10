package com.prem.tejas.data.repository

import com.prem.tejas.core.common.IoDispatcher
import com.prem.tejas.data.local.DatabaseTransactionRunner
import com.prem.tejas.data.local.dao.HabitCompletionDao
import com.prem.tejas.data.local.dao.HabitDao
import com.prem.tejas.data.local.dao.HabitScheduleHistoryDao
import com.prem.tejas.data.local.entity.HabitCompletionEntity
import com.prem.tejas.data.local.entity.HabitScheduleHistoryEntity
import com.prem.tejas.data.mapper.toDomain
import com.prem.tejas.data.mapper.toEntity
import com.prem.tejas.domain.model.Habit
import com.prem.tejas.domain.model.HabitCompletion
import com.prem.tejas.domain.model.HabitDetails
import com.prem.tejas.domain.model.HabitSchedule
import com.prem.tejas.domain.model.HabitScheduleHistory
import com.prem.tejas.domain.model.HabitScheduleType
import com.prem.tejas.domain.repository.HabitRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

class HabitRepositoryImpl @Inject constructor(
    private val habitDao: HabitDao,
    private val habitCompletionDao: HabitCompletionDao,
    private val habitScheduleHistoryDao: HabitScheduleHistoryDao,
    private val transactionRunner: DatabaseTransactionRunner,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : HabitRepository {

    override fun observeActiveHabits(): Flow<List<Habit>> =
        habitDao.observeActive().map { list -> list.map { it.toDomain() } }

    override fun observeArchivedHabits(): Flow<List<Habit>> =
        habitDao.observeArchived().map { list -> list.map { it.toDomain() } }

    override fun observeHabitDetails(habitId: Long): Flow<HabitDetails?> {
        require(habitId > 0L) { "habitId must be positive" }
        return combine(
            habitDao.observeById(habitId),
            habitCompletionDao.observeForHabit(habitId),
            habitScheduleHistoryDao.observeForHabit(habitId)
        ) { habitEntity, completions, history ->
            habitEntity?.let { entity ->
                HabitDetails(
                    habit = entity.toDomain(),
                    completions = completions.map { it.toDomain() },
                    scheduleHistory = history.map { it.toDomain() }
                )
            }
        }
    }

    override fun observeCompletionsInRange(
        startEpochDay: Long,
        endEpochDay: Long
    ): Flow<List<HabitCompletion>> {
        require(endEpochDay >= startEpochDay) {
            "endEpochDay ($endEpochDay) must be >= startEpochDay ($startEpochDay)"
        }
        return habitCompletionDao.observeInRange(startEpochDay, endEpochDay)
            .map { list -> list.map { it.toDomain() } }
    }

    override fun observeAllScheduleHistory(): Flow<List<HabitScheduleHistory>> =
        habitScheduleHistoryDao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun getHabitById(habitId: Long): Habit? = withContext(ioDispatcher) {
        require(habitId > 0L) { "habitId must be positive" }
        habitDao.getById(habitId)?.toDomain()
    }

    override suspend fun createHabit(
        habit: Habit,
        effectiveFromEpochDay: Long
    ): Long = withContext(ioDispatcher) {
        require(habit.id >= 0L) { "Habit id cannot be negative" }
        validateHabit(habit)

        transactionRunner.runInTransaction {
            val habitId = habitDao.insert(habit.toEntity())
            habitScheduleHistoryDao.insert(
                HabitScheduleHistoryEntity(
                    habitId = habitId,
                    scheduleType = habit.schedule.scheduleType,
                    weekdayMask = normalizedMask(habit.schedule),
                    dailyTarget = habit.schedule.dailyTarget,
                    effectiveFromEpochDay = effectiveFromEpochDay,
                    recordedAtMillis = habit.createdAtMillis
                )
            )
            habitId
        }
    }

    override suspend fun updateHabit(habit: Habit) = withContext(ioDispatcher) {
        require(habit.id > 0L) { "Habit id must be positive for update" }
        validateHabit(habit)

        transactionRunner.runInTransaction {
            val existing = habitDao.getById(habit.id)
                ?: throw IllegalArgumentException("Habit ${habit.id} does not exist")
            val normalizedSchedule = habit.schedule.copy(
                weekdayMask = normalizedMask(habit.schedule)
            )
            val normalizedHabit = habit.copy(schedule = normalizedSchedule)
            habitDao.update(normalizedHabit.toEntity())

            val existingSchedule = existing.toDomain().schedule
            if (existingSchedule != normalizedSchedule) {
                // Schedule changes take effect on the next local calendar day so the current
                // day remains evaluated against the schedule active at the start of today.
                val nextDayEpochDay = LocalDate.now(ZoneId.systemDefault()).plusDays(1).toEpochDay()
                habitScheduleHistoryDao.insert(
                    HabitScheduleHistoryEntity(
                        habitId = habit.id,
                        scheduleType = normalizedSchedule.scheduleType,
                        weekdayMask = normalizedSchedule.weekdayMask,
                        dailyTarget = normalizedSchedule.dailyTarget,
                        effectiveFromEpochDay = nextDayEpochDay,
                        recordedAtMillis = habit.updatedAtMillis
                    )
                )
            }
        }
    }

    override suspend fun changeHabitSchedule(
        habitId: Long,
        newSchedule: HabitSchedule,
        effectiveFromEpochDay: Long,
        updatedAtMillis: Long
    ) = withContext(ioDispatcher) {
        require(habitId > 0L) { "habitId must be positive" }
        validateSchedule(newSchedule)
        val mask = normalizedMask(newSchedule)

        transactionRunner.runInTransaction {
            val existing = habitDao.getById(habitId)
                ?: throw IllegalArgumentException("Habit $habitId does not exist")

            val currentSchedule = existing.toDomain().schedule
            val targetChanged = currentSchedule.scheduleType != newSchedule.scheduleType ||
                currentSchedule.weekdayMask != mask ||
                currentSchedule.dailyTarget != newSchedule.dailyTarget

            habitDao.updateSchedule(
                habitId = habitId,
                scheduleType = newSchedule.scheduleType,
                weekdayMask = mask,
                dailyTarget = newSchedule.dailyTarget,
                updatedAtMillis = updatedAtMillis
            )

            val latestHistory = habitScheduleHistoryDao.getLatestForHabit(habitId)
            if (targetChanged || latestHistory == null) {
                habitScheduleHistoryDao.insert(
                    HabitScheduleHistoryEntity(
                        habitId = habitId,
                        scheduleType = newSchedule.scheduleType,
                        weekdayMask = mask,
                        dailyTarget = newSchedule.dailyTarget,
                        effectiveFromEpochDay = effectiveFromEpochDay,
                        recordedAtMillis = updatedAtMillis
                    )
                )
            }
        }
    }

    override suspend fun setHabitArchived(
        habitId: Long,
        isArchived: Boolean,
        updatedAtMillis: Long
    ) = withContext(ioDispatcher) {
        require(habitId > 0L) { "habitId must be positive" }
        habitDao.setArchived(habitId, isArchived, updatedAtMillis)
    }

    override suspend fun deleteHabit(habitId: Long) = withContext(ioDispatcher) {
        require(habitId > 0L) { "habitId must be positive" }
        habitDao.deleteById(habitId)
    }

    override suspend fun recordCompletion(
        habitId: Long,
        epochDay: Long,
        completedCount: Int,
        completedAtMillis: Long
    ) = withContext(ioDispatcher) {
        require(habitId > 0L) { "habitId must be positive" }
        require(completedCount >= 0) { "completedCount cannot be negative" }

        transactionRunner.runInTransaction {
            if (completedCount == 0) {
                habitCompletionDao.deleteForHabitAndDay(habitId, epochDay)
                return@runInTransaction
            }

            val habit = habitDao.getById(habitId)
                ?: throw IllegalArgumentException("Habit $habitId does not exist")
            val existing = habitCompletionDao.getForHabitAndDay(habitId, epochDay)
            if (existing != null) {
                habitCompletionDao.update(
                    existing.copy(
                        completedCount = completedCount,
                        targetCountSnapshot = existing.targetCountSnapshot.coerceAtLeast(1),
                        completedAtMillis = completedAtMillis
                    )
                )
            } else {
                habitCompletionDao.insert(
                    HabitCompletionEntity(
                        habitId = habitId,
                        epochDay = epochDay,
                        completedCount = completedCount,
                        targetCountSnapshot = habit.dailyTarget.coerceAtLeast(1),
                        completedAtMillis = completedAtMillis
                    )
                )
            }
        }
    }

    override suspend fun incrementCompletion(
        habitId: Long,
        epochDay: Long,
        completedAtMillis: Long
    ): Unit = withContext(ioDispatcher) {
        require(habitId > 0L) { "habitId must be positive" }

        transactionRunner.runInTransaction<Unit> {
            val habit = habitDao.getById(habitId)
                ?: throw IllegalArgumentException("Habit $habitId does not exist")
            val existing = habitCompletionDao.getForHabitAndDay(habitId, epochDay)
            if (existing != null) {
                habitCompletionDao.update(
                    existing.copy(
                        completedCount = existing.completedCount + 1,
                        completedAtMillis = completedAtMillis
                    )
                )
            } else {
                habitCompletionDao.insert(
                    HabitCompletionEntity(
                        habitId = habitId,
                        epochDay = epochDay,
                        completedCount = 1,
                        targetCountSnapshot = habit.dailyTarget.coerceAtLeast(1),
                        completedAtMillis = completedAtMillis
                    )
                )
            }
        }
    }

    override suspend fun removeCompletion(
        habitId: Long,
        epochDay: Long
    ) = withContext(ioDispatcher) {
        require(habitId > 0L) { "habitId must be positive" }
        habitCompletionDao.deleteForHabitAndDay(habitId, epochDay)
    }

    private fun validateHabit(habit: Habit) {
        require(habit.title.isNotBlank()) { "Habit title cannot be blank" }
        validateSchedule(habit.schedule)
    }

    private fun validateSchedule(schedule: HabitSchedule) {
        require(schedule.dailyTarget >= 1) {
            "dailyTarget (${schedule.dailyTarget}) must be >= 1"
        }
        if (schedule.scheduleType == HabitScheduleType.WEEKLY) {
            val masked = schedule.weekdayMask and HabitSchedule.ALL_DAYS_MASK
            require(masked != 0) { "Weekly habit must include at least one weekday" }
        }
    }

    private fun normalizedMask(schedule: HabitSchedule): Int = when (schedule.scheduleType) {
        HabitScheduleType.DAILY -> HabitSchedule.ALL_DAYS_MASK
        HabitScheduleType.WEEKLY -> schedule.weekdayMask and HabitSchedule.ALL_DAYS_MASK
    }
}

