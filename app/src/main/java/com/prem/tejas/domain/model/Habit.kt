package com.prem.tejas.domain.model

import java.time.DayOfWeek
import java.time.LocalDate

enum class HabitCategory {
    HEALTH,
    FITNESS,
    MINDFULNESS,
    LEARNING,
    PRODUCTIVITY,
    OTHER
}

enum class HabitScheduleType {
    DAILY,
    WEEKLY
}

data class HabitSchedule(
    val scheduleType: HabitScheduleType = HabitScheduleType.DAILY,
    val weekdayMask: Int = ALL_DAYS_MASK,
    val dailyTarget: Int = 1
) {
    fun isScheduledOn(date: LocalDate): Boolean = when (scheduleType) {
        HabitScheduleType.DAILY -> true
        HabitScheduleType.WEEKLY -> (weekdayMask and bitFor(date.dayOfWeek)) != 0
    }

    companion object {
        const val ALL_DAYS_MASK = 0b1111111 // 127 (Mon..Sun)

        fun bitFor(dayOfWeek: DayOfWeek): Int = 1 shl (dayOfWeek.value - 1)

        fun maskFor(days: Set<DayOfWeek>): Int =
            days.fold(0) { mask, day -> mask or bitFor(day) }
    }
}

data class Habit(
    val id: Long = 0L,
    val title: String,
    val description: String = "",
    val category: HabitCategory = HabitCategory.HEALTH,
    val schedule: HabitSchedule = HabitSchedule(),
    val isArchived: Boolean = false,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

data class HabitCompletion(
    val id: Long = 0L,
    val habitId: Long,
    val epochDay: Long,
    val completedCount: Int = 1,
    val targetCountSnapshot: Int = 1,
    val completedAtMillis: Long
) {
    val isSatisfied: Boolean
        get() = completedCount >= targetCountSnapshot.coerceAtLeast(1)
}

data class HabitScheduleHistory(
    val id: Long = 0L,
    val habitId: Long,
    val schedule: HabitSchedule,
    val effectiveFromEpochDay: Long,
    val recordedAtMillis: Long
)

data class HabitDetails(
    val habit: Habit,
    val completions: List<HabitCompletion>,
    val scheduleHistory: List<HabitScheduleHistory>
)

