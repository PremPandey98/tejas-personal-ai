package com.prem.tejas.reminders

import com.prem.tejas.domain.model.ReminderRepeatRule
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

object ReminderRecurrenceCalculator {

    private const val MAX_ADVANCE_STEPS = 10_000

    /**
     * Computes the next occurrence strictly after [afterMillis] for recurring rules,
     * preserving local wall-clock time across DST/timezone boundaries.
     * Returns null when [repeatRule] is [ReminderRepeatRule.NONE].
     */
    fun nextOccurrenceMillis(
        triggerAtMillis: Long,
        repeatRule: ReminderRepeatRule,
        afterMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        if (repeatRule == ReminderRepeatRule.NONE) return null

        var candidate = ZonedDateTime.ofInstant(Instant.ofEpochMilli(triggerAtMillis), zoneId)
        var steps = 0
        while (candidate.toInstant().toEpochMilli() <= afterMillis && steps < MAX_ADVANCE_STEPS) {
            candidate = when (repeatRule) {
                ReminderRepeatRule.NONE -> return null
                ReminderRepeatRule.DAILY -> candidate.plusDays(1)
                ReminderRepeatRule.WEEKLY -> candidate.plusWeeks(1)
                ReminderRepeatRule.MONTHLY -> candidate.plusMonths(1)
            }
            steps++
        }
        return candidate.toInstant().toEpochMilli()
    }

    /**
     * Resolves the timestamp to schedule for an active reminder.
     * - One-shot reminders in the past return null (missed / overdue).
     * - Recurring reminders in the past advance to the next future occurrence.
     */
    fun resolveScheduleMillis(
        triggerAtMillis: Long,
        repeatRule: ReminderRepeatRule,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        if (triggerAtMillis > nowMillis) return triggerAtMillis
        return nextOccurrenceMillis(
            triggerAtMillis = triggerAtMillis,
            repeatRule = repeatRule,
            afterMillis = nowMillis,
            zoneId = zoneId
        )
    }
}

