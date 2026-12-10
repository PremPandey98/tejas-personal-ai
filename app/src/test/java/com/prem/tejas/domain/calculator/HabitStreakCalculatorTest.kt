package com.prem.tejas.domain.calculator

import com.prem.tejas.domain.model.Habit
import com.prem.tejas.domain.model.HabitCategory
import com.prem.tejas.domain.model.HabitCompletion
import com.prem.tejas.domain.model.HabitSchedule
import com.prem.tejas.domain.model.HabitScheduleHistory
import com.prem.tejas.domain.model.HabitScheduleType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset

class HabitStreakCalculatorTest {

    private val zone = ZoneOffset.UTC

    @Test
    fun emptyCompletionHistory_returnsZeroStreaksAndZeroWeeklyPercent() {
        val today = LocalDate.of(2026, 12, 6)
        val habit = sampleHabit(
            createdDate = today.minusDays(5),
            schedule = HabitSchedule(HabitScheduleType.DAILY, HabitSchedule.ALL_DAYS_MASK, 1)
        )
        val history = listOf(
            historyEntry(1L, habit.schedule, today.minusDays(5))
        )

        val stats = HabitStreakCalculator.calculateStats(
            habit = habit,
            completions = emptyList(),
            scheduleHistory = history,
            today = today,
            zoneId = zone
        )

        assertTrue(stats.isScheduledToday)
        assertFalse(stats.isCompletedToday)
        assertEquals(0, stats.currentStreak)
        assertEquals(0, stats.longestStreak)
        assertEquals(0, stats.weeklyCompletionPercent)
    }

    @Test
    fun dailyHabit_consecutiveCompletionsAndTodayGrace_computesAccurateStreak() {
        val today = LocalDate.of(2026, 12, 6)
        val created = today.minusDays(6)
        val habit = sampleHabit(createdDate = created)
        val history = listOf(historyEntry(1L, habit.schedule, created))

        // Completed on days -3, -2, -1; today not yet completed -> grace keeps streak = 3
        val completions = listOf(
            completion(today.minusDays(3)),
            completion(today.minusDays(2)),
            completion(today.minusDays(1))
        )

        val statsBeforeTodayDone = HabitStreakCalculator.calculateStats(
            habit = habit,
            completions = completions,
            scheduleHistory = history,
            today = today,
            zoneId = zone
        )
        assertEquals(3, statsBeforeTodayDone.currentStreak)
        assertEquals(3, statsBeforeTodayDone.longestStreak)
        assertFalse(statsBeforeTodayDone.isCompletedToday)

        // Complete today -> streak becomes 4
        val statsWithToday = HabitStreakCalculator.calculateStats(
            habit = habit,
            completions = completions + completion(today),
            scheduleHistory = history,
            today = today,
            zoneId = zone
        )
        assertEquals(4, statsWithToday.currentStreak)
        assertEquals(4, statsWithToday.longestStreak)
        assertTrue(statsWithToday.isCompletedToday)
    }

    @Test
    fun dailyHabit_missedScheduledDayBreaksCurrentStreakButPreservesLongest() {
        val today = LocalDate.of(2026, 12, 10)
        val created = today.minusDays(9)
        val habit = sampleHabit(createdDate = created)
        val history = listOf(historyEntry(1L, habit.schedule, created))

        // Streak of 4 (-9..-6), missed -5, then streak of 2 (-1, 0)
        val completions = listOf(
            completion(today.minusDays(9)),
            completion(today.minusDays(8)),
            completion(today.minusDays(7)),
            completion(today.minusDays(6)),
            completion(today.minusDays(1)),
            completion(today)
        )

        val stats = HabitStreakCalculator.calculateStats(
            habit = habit,
            completions = completions,
            scheduleHistory = history,
            today = today,
            zoneId = zone
        )
        assertEquals(2, stats.currentStreak)
        assertEquals(4, stats.longestStreak)
    }

    @Test
    fun weeklyHabit_skipsRestDaysWithoutBreakingStreakAndComputesWeeklyPercent() {
        // 2026-12-06 is Sunday; Mon/Wed/Fri in this week are Nov 30 (Mon), Dec 2 (Wed), Dec 4 (Fri)
        val sunday = LocalDate.of(2026, 12, 6)
        val created = LocalDate.of(2026, 11, 23)
        val mwfMask = HabitSchedule.maskFor(
            setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
        )
        val weeklySchedule = HabitSchedule(HabitScheduleType.WEEKLY, mwfMask, 1)
        val habit = sampleHabit(createdDate = created, schedule = weeklySchedule)
        val history = listOf(historyEntry(1L, weeklySchedule, created))

        // Complete Nov 27 (Fri), Nov 30 (Mon), Dec 2 (Wed), Dec 4 (Fri)
        val completions = listOf(
            completion(LocalDate.of(2026, 11, 27)),
            completion(LocalDate.of(2026, 11, 30)),
            completion(LocalDate.of(2026, 12, 2)),
            completion(LocalDate.of(2026, 12, 4))
        )

        val stats = HabitStreakCalculator.calculateStats(
            habit = habit,
            completions = completions,
            scheduleHistory = history,
            today = sunday,
            zoneId = zone
        )

        assertFalse(stats.isScheduledToday)
        assertEquals(4, stats.currentStreak)
        assertEquals(4, stats.longestStreak)
        // Window Nov 30..Dec 6 has 3 scheduled days (Mon, Wed, Fri) and all 3 completed -> 100%
        assertEquals(100, stats.weeklyCompletionPercent)
    }

    @Test
    fun targetsGreaterThanOne_requiresMeetingTargetCountSnapshot() {
        val today = LocalDate.of(2026, 12, 6)
        val created = today.minusDays(2)
        val schedule = HabitSchedule(HabitScheduleType.DAILY, HabitSchedule.ALL_DAYS_MASK, dailyTarget = 3)
        val habit = sampleHabit(createdDate = created, schedule = schedule)
        val history = listOf(historyEntry(1L, schedule, created))

        val completions = listOf(
            completion(today.minusDays(2), completedCount = 3, targetSnapshot = 3),
            completion(today.minusDays(1), completedCount = 2, targetSnapshot = 3), // Incomplete!
            completion(today, completedCount = 3, targetSnapshot = 3)
        )

        val stats = HabitStreakCalculator.calculateStats(
            habit = habit,
            completions = completions,
            scheduleHistory = history,
            today = today,
            zoneId = zone
        )
        assertEquals(1, stats.currentStreak)
        assertEquals(1, stats.longestStreak)
        assertEquals(3, stats.todayCompletedCount)
        assertEquals(3, stats.todayTargetCount)
        // Window has 3 scheduled days (-2, -1, 0), 2 satisfied -> 66%
        assertEquals(66, stats.weeklyCompletionPercent)
    }

    @Test
    fun scheduleChange_evaluatesHistoricalDatesUsingPriorDailySchedule() {
        // Days 1..10 (Nov 25..Dec 4): Daily schedule, completed all 10 days!
        // On Dec 5 (Saturday): changed to Mon/Wed/Fri weekly schedule.
        // Dec 5 (Sat) and Dec 6 (Sun) are rest days under the new weekly schedule.
        // Historical 10 daily days MUST remain counted as a 10-day streak (not pruned to Mon/Wed/Fri)!
        val nov25 = LocalDate.of(2026, 11, 25)
        val dec5 = LocalDate.of(2026, 12, 5)
        val dec6 = LocalDate.of(2026, 12, 6)

        val dailySchedule = HabitSchedule(HabitScheduleType.DAILY, HabitSchedule.ALL_DAYS_MASK, 1)
        val mwfSchedule = HabitSchedule(
            HabitScheduleType.WEEKLY,
            HabitSchedule.maskFor(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)),
            1
        )

        val habit = sampleHabit(createdDate = nov25, schedule = mwfSchedule)
        val history = listOf(
            historyEntry(id = 1L, schedule = dailySchedule, effectiveFrom = nov25, recordedAt = 100L),
            historyEntry(id = 2L, schedule = mwfSchedule, effectiveFrom = dec5, recordedAt = 200L)
        )
        val completions = (0L..9L).map { offset -> completion(nov25.plusDays(offset)) }

        val stats = HabitStreakCalculator.calculateStats(
            habit = habit,
            completions = completions,
            scheduleHistory = history,
            today = dec6,
            zoneId = zone
        )

        assertEquals(10, stats.currentStreak)
        assertEquals(10, stats.longestStreak)
    }

    @Test
    fun sameDayScheduleChanges_resolvesLatestRecordedScheduleForToday() {
        val today = LocalDate.of(2026, 12, 6) // Sunday
        val dailySchedule = HabitSchedule(HabitScheduleType.DAILY, HabitSchedule.ALL_DAYS_MASK, 1)
        val weekdaysOnly = HabitSchedule(
            HabitScheduleType.WEEKLY,
            HabitSchedule.maskFor(setOf(DayOfWeek.MONDAY)),
            dailyTarget = 2
        )

        val habit = sampleHabit(createdDate = today, schedule = weekdaysOnly)
        val history = listOf(
            historyEntry(id = 1L, schedule = dailySchedule, effectiveFrom = today, recordedAt = 1_000L),
            historyEntry(id = 2L, schedule = weekdaysOnly, effectiveFrom = today, recordedAt = 2_000L)
        )

        val resolved = HabitStreakCalculator.resolveScheduleForDate(habit, history, today)
        assertEquals(weekdaysOnly, resolved)
    }

    @Test
    fun sameDayScheduleChanges_keepCurrentDayOnPreviousScheduleAndApplyNewOnNextDay() {
        val sunday = LocalDate.of(2026, 12, 6)
        val monday = sunday.plusDays(1) // 2026-12-07
        val created = sunday.minusDays(4) // 2026-12-02

        val initialDaily = HabitSchedule(HabitScheduleType.DAILY, HabitSchedule.ALL_DAYS_MASK, dailyTarget = 1)
        val firstChangeWeekly = HabitSchedule(
            HabitScheduleType.WEEKLY,
            HabitSchedule.maskFor(setOf(DayOfWeek.WEDNESDAY)),
            dailyTarget = 2
        )
        val secondChangeWeekly = HabitSchedule(
            HabitScheduleType.WEEKLY,
            HabitSchedule.maskFor(setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY)),
            dailyTarget = 3
        )

        val habit = sampleHabit(createdDate = created, schedule = secondChangeWeekly)
        // Initial schedule effective from created; two changes made on `sunday` become effective on `monday`
        val history = listOf(
            historyEntry(id = 1L, schedule = initialDaily, effectiveFrom = created, recordedAt = 100L),
            historyEntry(id = 2L, schedule = firstChangeWeekly, effectiveFrom = monday, recordedAt = 1_000L),
            historyEntry(id = 3L, schedule = secondChangeWeekly, effectiveFrom = monday, recordedAt = 2_000L)
        )
        // User completed all 5 daily days including `sunday`
        val completions = (0L..4L).map { offset -> completion(created.plusDays(offset)) }

        // On `sunday`: previous Daily schedule (target=1) still applies, streak = 5
        assertEquals(initialDaily, HabitStreakCalculator.resolveScheduleForDate(habit, history, sunday))
        val sundayStats = HabitStreakCalculator.calculateStats(
            habit = habit,
            completions = completions,
            scheduleHistory = history,
            today = sunday,
            zoneId = zone
        )
        assertTrue(sundayStats.isScheduledToday)
        assertTrue(sundayStats.isCompletedToday)
        assertEquals(5, sundayStats.currentStreak)
        assertEquals(5, sundayStats.longestStreak)

        // On `monday`: latest same-day change (secondChangeWeekly) applies deterministically,
        // while historical 5-day streak remains intact (grace for Monday before completion)
        assertEquals(secondChangeWeekly, HabitStreakCalculator.resolveScheduleForDate(habit, history, monday))
        val mondayStats = HabitStreakCalculator.calculateStats(
            habit = habit,
            completions = completions,
            scheduleHistory = history,
            today = monday,
            zoneId = zone
        )
        assertTrue(mondayStats.isScheduledToday)
        assertEquals(3, mondayStats.todayTargetCount)
        assertEquals(5, mondayStats.currentStreak)
        assertEquals(5, mondayStats.longestStreak)
    }

    private fun sampleHabit(
        createdDate: LocalDate,
        schedule: HabitSchedule = HabitSchedule()
    ): Habit {
        val millis = createdDate.atStartOfDay(zone).toInstant().toEpochMilli()
        return Habit(
            id = 1L,
            title = "Hydrate",
            category = HabitCategory.HEALTH,
            schedule = schedule,
            createdAtMillis = millis,
            updatedAtMillis = millis
        )
    }

    private fun historyEntry(
        id: Long,
        schedule: HabitSchedule,
        effectiveFrom: LocalDate,
        recordedAt: Long = 100L
    ) = HabitScheduleHistory(
        id = id,
        habitId = 1L,
        schedule = schedule,
        effectiveFromEpochDay = effectiveFrom.toEpochDay(),
        recordedAtMillis = recordedAt
    )

    private fun completion(
        date: LocalDate,
        completedCount: Int = 1,
        targetSnapshot: Int = 1
    ) = HabitCompletion(
        id = date.toEpochDay(),
        habitId = 1L,
        epochDay = date.toEpochDay(),
        completedCount = completedCount,
        targetCountSnapshot = targetSnapshot,
        completedAtMillis = date.atStartOfDay(zone).toInstant().toEpochMilli()
    )
}

