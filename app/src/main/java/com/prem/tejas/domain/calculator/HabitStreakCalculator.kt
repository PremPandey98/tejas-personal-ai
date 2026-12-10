package com.prem.tejas.domain.calculator

import com.prem.tejas.domain.model.Habit
import com.prem.tejas.domain.model.HabitCompletion
import com.prem.tejas.domain.model.HabitSchedule
import com.prem.tejas.domain.model.HabitScheduleHistory
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class HabitStreakStats(
    val isScheduledToday: Boolean,
    val todayCompletedCount: Int,
    val todayTargetCount: Int,
    val isCompletedToday: Boolean,
    val currentStreak: Int,
    val longestStreak: Int,
    val weeklyCompletionPercent: Int
)

/**
 * Pure calculator for habit scheduling, streaks, and rolling weekly completion rates.
 *
 * Exact rules:
 * 1. **Historical & Same-Day Schedule Resolution**:
 *    Initial habit creation records a [HabitScheduleHistory] entry effective on the creation day.
 *    Any subsequent schedule change made on day `D` is recorded with `effectiveFromEpochDay = D + 1`
 *    (next local calendar day), so the schedule active at the start of day `D` governs the entire
 *    day `D` even if the user edits the schedule after completing today's habit.
 *    For any date `d` (`epochDay = d.toEpochDay()`), pick the [HabitScheduleHistory] entry with
 *    `effectiveFromEpochDay <= epochDay` that has the greatest `(effectiveFromEpochDay,
 *    recordedAtMillis, id)`. If multiple schedule changes occur on the same day `D`, all prior
 *    entries remain preserved and `D + 1` deterministically resolves to the latest
 *    `(recordedAtMillis, id)`. If `d` precedes all history entries, the earliest recorded schedule
 *    is used (falling back to `habit.schedule` if history is empty).
 * 2. **Daily Satisfaction**:
 *    A date `d` is satisfied when a [HabitCompletion] exists for `d` with
 *    `completedCount >= targetCountSnapshot.coerceAtLeast(1)`.
 * 3. **Scheduled vs. Rest Days**:
 *    `DAILY` schedules are active every day; `WEEKLY` schedules are active only on weekdays present
 *    in `weekdayMask`. Unscheduled rest days do not break or increment streaks.
 * 4. **Current Streak & Today Grace**:
 *    - If `today` is scheduled and satisfied, counting starts at `today` (including `today`).
 *    - If `today` is scheduled and incomplete, `today` is granted grace (streak does not reset
 *      before midnight) and counting begins at `today.minusDays(1)`.
 *    - Unscheduled days encountered while walking backward to `startBoundary` are skipped cleanly.
 *    - An incomplete scheduled day strictly before `today` terminates the current streak.
 * 5. **Longest Streak**:
 *    Scans chronologically from `startBoundary` (`minOf(createdLocalDate, earliestHistoryDay,
 *    earliestCompletionDay)`) through `today`, tracking the maximum consecutive satisfied scheduled
 *    days while skipping unscheduled rest days and resetting to 0 on missed scheduled days before
 *    `today`.
 * 6. **Weekly Completion Percentage**:
 *    Evaluated over `[maxOf(today - 6, startBoundary) .. today]` as
 *    `(completedScheduledDays * 100) / scheduledDays`, returning `0` when `scheduledDays == 0`.
 */
object HabitStreakCalculator {

    fun resolveScheduleForDate(
        habit: Habit,
        scheduleHistory: List<HabitScheduleHistory>,
        date: LocalDate
    ): HabitSchedule {
        if (scheduleHistory.isEmpty()) return habit.schedule
        val epochDay = date.toEpochDay()
        val comparator = compareBy<HabitScheduleHistory> { it.effectiveFromEpochDay }
            .thenBy { it.recordedAtMillis }
            .thenBy { it.id }

        val activeOnDate = scheduleHistory
            .filter { it.effectiveFromEpochDay <= epochDay }
            .maxWithOrNull(comparator)

        val fallbackEarliest = scheduleHistory.minWithOrNull(comparator)
        return (activeOnDate ?: fallbackEarliest)?.schedule ?: habit.schedule
    }

    fun calculateStats(
        habit: Habit,
        completions: List<HabitCompletion>,
        scheduleHistory: List<HabitScheduleHistory>,
        today: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): HabitStreakStats {
        val completionByEpochDay = completions.associateBy { it.epochDay }
        val todayEpochDay = today.toEpochDay()
        val todaySchedule = resolveScheduleForDate(habit, scheduleHistory, today)
        val isScheduledToday = todaySchedule.isScheduledOn(today)

        val todayCompletion = completionByEpochDay[todayEpochDay]
        val todayTargetCount = (todayCompletion?.targetCountSnapshot ?: todaySchedule.dailyTarget)
            .coerceAtLeast(1)
        val todayCompletedCount = (todayCompletion?.completedCount ?: 0).coerceAtLeast(0)
        val isCompletedToday = todayCompletedCount >= todayTargetCount

        val createdEpochDay = Instant.ofEpochMilli(habit.createdAtMillis)
            .atZone(zoneId)
            .toLocalDate()
            .toEpochDay()
        val earliestHistoryDay = scheduleHistory.minOfOrNull { it.effectiveFromEpochDay }
        val earliestCompletionDay = completions.minOfOrNull { it.epochDay }

        val startBoundaryEpochDay = listOfNotNull(
            createdEpochDay,
            earliestHistoryDay,
            earliestCompletionDay
        ).minOrNull() ?: todayEpochDay

        val startDate = LocalDate.ofEpochDay(minOf(startBoundaryEpochDay, todayEpochDay))

        val currentStreak = computeCurrentStreak(
            habit = habit,
            scheduleHistory = scheduleHistory,
            completionByEpochDay = completionByEpochDay,
            startDate = startDate,
            today = today,
            includeToday = isScheduledToday && isCompletedToday
        )

        val longestStreak = computeLongestStreak(
            habit = habit,
            scheduleHistory = scheduleHistory,
            completionByEpochDay = completionByEpochDay,
            startDate = startDate,
            today = today
        )

        val weeklyPercent = computeWeeklyCompletionPercent(
            habit = habit,
            scheduleHistory = scheduleHistory,
            completionByEpochDay = completionByEpochDay,
            startDate = startDate,
            today = today
        )

        return HabitStreakStats(
            isScheduledToday = isScheduledToday,
            todayCompletedCount = todayCompletedCount,
            todayTargetCount = todayTargetCount,
            isCompletedToday = isCompletedToday,
            currentStreak = currentStreak,
            longestStreak = maxOf(longestStreak, currentStreak),
            weeklyCompletionPercent = weeklyPercent
        )
    }

    private fun computeCurrentStreak(
        habit: Habit,
        scheduleHistory: List<HabitScheduleHistory>,
        completionByEpochDay: Map<Long, HabitCompletion>,
        startDate: LocalDate,
        today: LocalDate,
        includeToday: Boolean
    ): Int {
        var streak = 0
        var cursor = if (includeToday) today else today.minusDays(1)
        while (!cursor.isBefore(startDate)) {
            val schedule = resolveScheduleForDate(habit, scheduleHistory, cursor)
            if (schedule.isScheduledOn(cursor)) {
                val completion = completionByEpochDay[cursor.toEpochDay()]
                if (completion != null && completion.isSatisfied) {
                    streak++
                } else {
                    break
                }
            }
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    private fun computeLongestStreak(
        habit: Habit,
        scheduleHistory: List<HabitScheduleHistory>,
        completionByEpochDay: Map<Long, HabitCompletion>,
        startDate: LocalDate,
        today: LocalDate
    ): Int {
        var longest = 0
        var running = 0
        var cursor = startDate
        while (!cursor.isAfter(today)) {
            val schedule = resolveScheduleForDate(habit, scheduleHistory, cursor)
            if (schedule.isScheduledOn(cursor)) {
                val completion = completionByEpochDay[cursor.toEpochDay()]
                if (completion != null && completion.isSatisfied) {
                    running++
                    if (running > longest) longest = running
                } else if (cursor != today) {
                    running = 0
                }
            }
            cursor = cursor.plusDays(1)
        }
        return longest
    }

    private fun computeWeeklyCompletionPercent(
        habit: Habit,
        scheduleHistory: List<HabitScheduleHistory>,
        completionByEpochDay: Map<Long, HabitCompletion>,
        startDate: LocalDate,
        today: LocalDate
    ): Int {
        val windowStart = maxOf(today.minusDays(6), startDate)
        var scheduledCount = 0
        var satisfiedCount = 0
        var cursor = windowStart
        while (!cursor.isAfter(today)) {
            val schedule = resolveScheduleForDate(habit, scheduleHistory, cursor)
            if (schedule.isScheduledOn(cursor)) {
                scheduledCount++
                val completion = completionByEpochDay[cursor.toEpochDay()]
                if (completion != null && completion.isSatisfied) {
                    satisfiedCount++
                }
            }
            cursor = cursor.plusDays(1)
        }
        return if (scheduledCount == 0) 0 else (satisfiedCount * 100) / scheduledCount
    }
}

