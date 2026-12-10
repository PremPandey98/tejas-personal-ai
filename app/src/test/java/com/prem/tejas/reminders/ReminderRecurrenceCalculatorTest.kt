package com.prem.tejas.reminders

import com.prem.tejas.domain.model.ReminderRepeatRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class ReminderRecurrenceCalculatorTest {

    private val zone = ZoneId.of("UTC")

    @Test
    fun nextOccurrenceMillis_none_returnsNull() {
        val base = ZonedDateTime.of(2026, 12, 5, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertNull(
            ReminderRecurrenceCalculator.nextOccurrenceMillis(
                triggerAtMillis = base,
                repeatRule = ReminderRepeatRule.NONE,
                afterMillis = base,
                zoneId = zone
            )
        )
    }

    @Test
    fun nextOccurrenceMillis_daily_advancesPastMissedOccurrences() {
        val base = ZonedDateTime.of(2026, 12, 1, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        val after = ZonedDateTime.of(2026, 12, 4, 10, 0, 0, 0, zone).toInstant().toEpochMilli()
        val expected = ZonedDateTime.of(2026, 12, 5, 9, 0, 0, 0, zone).toInstant().toEpochMilli()

        val actual = ReminderRecurrenceCalculator.nextOccurrenceMillis(
            triggerAtMillis = base,
            repeatRule = ReminderRepeatRule.DAILY,
            afterMillis = after,
            zoneId = zone
        )
        assertEquals(expected, actual)
    }

    @Test
    fun nextOccurrenceMillis_weeklyAndMonthly_advanceCorrectly() {
        val base = ZonedDateTime.of(2026, 12, 5, 14, 30, 0, 0, zone).toInstant().toEpochMilli()
        val expectedWeekly = ZonedDateTime.of(2026, 12, 12, 14, 30, 0, 0, zone).toInstant().toEpochMilli()
        val expectedMonthly = ZonedDateTime.of(2027, 1, 5, 14, 30, 0, 0, zone).toInstant().toEpochMilli()

        assertEquals(
            expectedWeekly,
            ReminderRecurrenceCalculator.nextOccurrenceMillis(base, ReminderRepeatRule.WEEKLY, base, zone)
        )
        assertEquals(
            expectedMonthly,
            ReminderRecurrenceCalculator.nextOccurrenceMillis(base, ReminderRepeatRule.MONTHLY, base, zone)
        )
    }

    @Test
    fun resolveScheduleMillis_pastOneShot_returnsNull() {
        val past = ZonedDateTime.of(2026, 12, 4, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        val now = ZonedDateTime.of(2026, 12, 5, 9, 0, 0, 0, zone).toInstant().toEpochMilli()

        assertNull(
            ReminderRecurrenceCalculator.resolveScheduleMillis(
                triggerAtMillis = past,
                repeatRule = ReminderRepeatRule.NONE,
                nowMillis = now,
                zoneId = zone
            )
        )
    }
}

