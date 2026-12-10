package com.prem.tejas.calendar

import com.prem.tejas.domain.model.CalendarEvent
import com.prem.tejas.domain.model.CalendarEventCategory
import com.prem.tejas.domain.repository.CalendarRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarSchedulingTest {

    @Test
    fun computeTriggerAtMillis_zeroMinuteLeadTime_returnsStartTime() {
        val event = sampleEvent(
            id = 1L,
            startTimeMillis = 1_700_000_000_000L,
            endTimeMillis = 1_700_003_600_000L,
            reminderEnabled = true,
            reminderMinutesBefore = 0
        )

        assertEquals(
            1_700_000_000_000L,
            CalendarTriggerCalculator.computeTriggerAtMillis(event)
        )
    }

    @Test
    fun computeTriggerAtMillis_positiveLeadTime_subtractsMinutes() {
        val start = 1_700_000_000_000L
        val event = sampleEvent(
            id = 2L,
            startTimeMillis = start,
            endTimeMillis = start + 3_600_000L,
            reminderEnabled = true,
            reminderMinutesBefore = 15
        )

        assertEquals(
            start - 15 * 60_000L,
            CalendarTriggerCalculator.computeTriggerAtMillis(event)
        )
    }

    @Test
    fun computeTriggerAtMillis_disabledReminder_returnsNull() {
        val event = sampleEvent(
            id = 3L,
            startTimeMillis = 1_700_000_000_000L,
            endTimeMillis = 1_700_003_600_000L,
            reminderEnabled = false,
            reminderMinutesBefore = 10
        )

        assertNull(CalendarTriggerCalculator.computeTriggerAtMillis(event))
    }

    @Test
    fun resolveScheduleMillis_pastTriggerTime_returnsNull() {
        val now = 1_700_000_000_000L
        // Event starts 5 min in the future, but lead time is 10 min -> trigger was 5 min ago.
        val event = sampleEvent(
            id = 4L,
            startTimeMillis = now + 5 * 60_000L,
            endTimeMillis = now + 60 * 60_000L,
            reminderEnabled = true,
            reminderMinutesBefore = 10
        )

        assertNull(CalendarTriggerCalculator.resolveScheduleMillis(event, nowMillis = now))
    }

    @Test
    fun computeTriggerAtMillis_invalidTimestampsOrOverflow_returnsNull() {
        val negativeStart = sampleEvent(id = 5L, startTimeMillis = -10L, endTimeMillis = 100L)
        val endBeforeStart = sampleEvent(id = 6L, startTimeMillis = 10_000L, endTimeMillis = 5_000L)
        val negativeLead = sampleEvent(
            id = 7L,
            startTimeMillis = 100_000L,
            endTimeMillis = 200_000L,
            reminderMinutesBefore = -5
        )
        val overflowLead = sampleEvent(
            id = 8L,
            startTimeMillis = 1_000L,
            endTimeMillis = 2_000L,
            reminderMinutesBefore = Int.MAX_VALUE
        )
        val zeroId = sampleEvent(id = 0L, startTimeMillis = 100_000L, endTimeMillis = 200_000L)

        assertNull(CalendarTriggerCalculator.computeTriggerAtMillis(negativeStart))
        assertNull(CalendarTriggerCalculator.computeTriggerAtMillis(endBeforeStart))
        assertNull(CalendarTriggerCalculator.computeTriggerAtMillis(negativeLead))
        assertNull(CalendarTriggerCalculator.computeTriggerAtMillis(overflowLead))
        assertNull(CalendarTriggerCalculator.computeTriggerAtMillis(zeroId))
    }

    @Test
    fun alarmAndNotificationIds_doNotCollideWithReminderIds() {
        for (id in 1L..20L) {
            val reminderRequestCode = (id xor (id ushr 32)).toInt()
            val calendarRequestCode = CalendarAlarmScheduler.requestCodeFor(id)
            assertNotEquals(reminderRequestCode, calendarRequestCode)

            val calendarNotificationId = CalendarNotificationManager.notificationIdFor(id)
            assertTrue(calendarNotificationId < 0)
            assertNotEquals(reminderRequestCode, calendarNotificationId)
        }
    }

    @Test
    fun bootRestoration_schedulesOnlyEligibleFutureEvents() = runTest {
        val now = 1_700_000_000_000L
        val eligible = sampleEvent(
            id = 10L,
            title = "Eligible",
            startTimeMillis = now + 30 * 60_000L,
            endTimeMillis = now + 60 * 60_000L,
            reminderEnabled = true,
            reminderMinutesBefore = 10
        )
        val pastTrigger = sampleEvent(
            id = 11L,
            title = "Past Trigger",
            startTimeMillis = now + 5 * 60_000L,
            endTimeMillis = now + 60 * 60_000L,
            reminderEnabled = true,
            reminderMinutesBefore = 15
        )
        val disabled = sampleEvent(
            id = 12L,
            title = "Disabled",
            startTimeMillis = now + 45 * 60_000L,
            endTimeMillis = now + 60 * 60_000L,
            reminderEnabled = false,
            reminderMinutesBefore = 10
        )

        val scheduledIds = mutableListOf<Long>()
        val fakeRepo = object : CalendarRepository {
            override fun observeEventsInRange(rangeStartMillis: Long, rangeEndMillis: Long): Flow<List<CalendarEvent>> = emptyFlow()
            override fun observeEventsForDate(dayStartMillis: Long, dayEndMillis: Long): Flow<List<CalendarEvent>> = emptyFlow()
            override fun observeEventById(id: Long): Flow<CalendarEvent?> = emptyFlow()
            override suspend fun getEventById(id: Long): CalendarEvent? = null
            override suspend fun getUpcomingNotificationEvents(nowMillis: Long): List<CalendarEvent> =
                listOf(eligible, pastTrigger, disabled)
            override suspend fun insertEvent(event: CalendarEvent): Long = 0L
            override suspend fun updateEvent(event: CalendarEvent) {}
            override suspend fun deleteEvent(event: CalendarEvent) {}
            override suspend fun deleteEventById(id: Long) {}
        }

        val fakeScheduler = object : CalendarScheduler {
            override fun canScheduleExactAlarms(): Boolean = true
            override fun schedule(event: CalendarEvent, nowMillis: Long): CalendarScheduleResult {
                val resolved = CalendarTriggerCalculator.resolveScheduleMillis(event, nowMillis)
                    ?: return CalendarScheduleResult.SkippedPast
                scheduledIds.add(event.id)
                return CalendarScheduleResult.Exact(resolved)
            }
            override fun cancel(eventId: Long) {}
        }

        CalendarBootReceiver.restoreUpcomingCalendarAlarms(
            calendarRepository = fakeRepo,
            calendarScheduler = fakeScheduler,
            nowMillis = now
        )

        assertEquals(listOf(10L), scheduledIds)
    }

    private fun sampleEvent(
        id: Long,
        title: String = "Test Event",
        startTimeMillis: Long,
        endTimeMillis: Long,
        reminderEnabled: Boolean = true,
        reminderMinutesBefore: Int = 10
    ) = CalendarEvent(
        id = id,
        title = title,
        description = "",
        startTimeMillis = startTimeMillis,
        endTimeMillis = endTimeMillis,
        isAllDay = false,
        category = CalendarEventCategory.PERSONAL,
        location = "",
        reminderEnabled = reminderEnabled,
        reminderMinutesBefore = reminderMinutesBefore,
        createdAtMillis = 1_000L,
        updatedAtMillis = 1_000L
    )
}

