package com.prem.tejas.data.repository

import com.prem.tejas.calendar.CalendarNotifier
import com.prem.tejas.calendar.CalendarScheduleResult
import com.prem.tejas.calendar.CalendarScheduler
import com.prem.tejas.data.local.converter.TejasTypeConverters
import com.prem.tejas.data.local.dao.CalendarEventDao
import com.prem.tejas.data.local.entity.CalendarEventEntity
import com.prem.tejas.domain.model.CalendarEvent
import com.prem.tejas.domain.model.CalendarEventCategory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarRepositoryImplTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val fakeDao = FakeCalendarEventDao()
    private val fakeScheduler = RecordingCalendarScheduler()
    private val fakeNotifier = RecordingCalendarNotifier()
    private val repository = CalendarRepositoryImpl(
        calendarEventDao = fakeDao,
        calendarScheduler = fakeScheduler,
        calendarNotifier = fakeNotifier,
        ioDispatcher = testDispatcher
    )

    @Test
    fun insertAndGetEvent_preservesGeneratedIdAndAllFields() = runTest {
        val event = sampleEvent(
            title = "Architecture Sync",
            description = "Review Room v2 schema",
            category = CalendarEventCategory.MEETING,
            location = "Studio A",
            reminderEnabled = true,
            reminderMinutesBefore = 15
        )

        val generatedId = repository.insertEvent(event)
        assertEquals(1L, generatedId)

        val stored = repository.getEventById(generatedId)
        assertEquals(event.copy(id = generatedId), stored)
    }

    @Test
    fun observeEventsForDate_handlesOverlapMultiDayAllDayAndDeterministicSort() = runTest {
        val dayStart = 1_000_000L
        val dayEnd = 2_000_000L

        // Out of range before
        repository.insertEvent(
            sampleEvent(
                title = "Before Day",
                startTimeMillis = 500_000L,
                endTimeMillis = 999_999L
            )
        )
        // Timed event later in the day (id = 2)
        repository.insertEvent(
            sampleEvent(
                title = "Evening Review",
                startTimeMillis = 1_800_000L,
                endTimeMillis = 1_900_000L
            )
        )
        // Multi-day event starting before dayStart and ending after dayEnd (id = 3)
        repository.insertEvent(
            sampleEvent(
                title = "Multi-day Offsite",
                startTimeMillis = 800_000L,
                endTimeMillis = 2_500_000L
            )
        )
        // All-day event on the day (id = 4)
        repository.insertEvent(
            sampleEvent(
                title = "All Day Focus",
                startTimeMillis = dayStart,
                endTimeMillis = dayEnd,
                isAllDay = true
            )
        )
        // Timed event with same start as multi-day? No, starts at dayStart (id = 5)
        repository.insertEvent(
            sampleEvent(
                title = "Morning Standup",
                startTimeMillis = dayStart,
                endTimeMillis = 1_100_000L
            )
        )
        // Out of range after
        repository.insertEvent(
            sampleEvent(
                title = "After Day",
                startTimeMillis = 2_000_001L,
                endTimeMillis = 2_500_000L
            )
        )

        val events = repository.observeEventsForDate(dayStart, dayEnd).first()
        assertEquals(
            listOf(
                "All Day Focus",
                "Multi-day Offsite",
                "Morning Standup",
                "Evening Review"
            ),
            events.map { it.title }
        )
    }

    @Test
    fun getUpcomingNotificationEvents_returnsOnlyEnabledFutureEventsSorted() = runTest {
        repository.insertEvent(
            sampleEvent(
                title = "Past Enabled",
                startTimeMillis = 900L,
                endTimeMillis = 950L,
                reminderEnabled = true
            )
        )
        repository.insertEvent(
            sampleEvent(
                title = "Future Disabled",
                startTimeMillis = 1_500L,
                endTimeMillis = 1_600L,
                reminderEnabled = false
            )
        )
        repository.insertEvent(
            sampleEvent(
                title = "Future Enabled Later",
                startTimeMillis = 2_000L,
                endTimeMillis = 2_100L,
                reminderEnabled = true
            )
        )
        repository.insertEvent(
            sampleEvent(
                title = "Future Enabled Sooner",
                startTimeMillis = 1_200L,
                endTimeMillis = 1_300L,
                reminderEnabled = true
            )
        )

        val upcoming = repository.getUpcomingNotificationEvents(nowMillis = 1_000L)
        assertEquals(
            listOf("Future Enabled Sooner", "Future Enabled Later"),
            upcoming.map { it.title }
        )
    }

    @Test
    fun updateAndDeleteEvent_updatesAndRemovesRecord() = runTest {
        val id = repository.insertEvent(sampleEvent(title = "Initial"))
        val existing = repository.getEventById(id)!!

        repository.updateEvent(
            existing.copy(
                title = "Updated",
                location = "Room 4",
                updatedAtMillis = 9_999L
            )
        )
        val updated = repository.observeEventById(id).first()
        assertEquals("Updated", updated?.title)
        assertEquals("Room 4", updated?.location)

        repository.deleteEventById(id)
        assertNull(repository.getEventById(id))
        assertEquals(listOf(id), fakeScheduler.cancelledIds)
        assertEquals(listOf(id, id), fakeNotifier.cancelledIds)
    }

    @Test
    fun repositorySchedulingIntegration_schedulesOnInsertReschedulesOnUpdateAndCancelsOnDisable() = runTest {
        val id = repository.insertEvent(
            sampleEvent(
                title = "Scheduled Event",
                startTimeMillis = 50_000L,
                endTimeMillis = 60_000L,
                reminderEnabled = true,
                reminderMinutesBefore = 10
            )
        )
        assertEquals(listOf(id), fakeScheduler.scheduledEvents.map { it.id })

        val saved = repository.getEventById(id)!!
        repository.updateEvent(saved.copy(reminderEnabled = false))
        assertEquals(listOf(id, id), fakeScheduler.scheduledEvents.map { it.id })
        assertEquals(listOf(id), fakeNotifier.cancelledIds)
    }

    @Test(expected = IllegalArgumentException::class)
    fun insertEvent_blankTitleThrows() = runTest {
        repository.insertEvent(sampleEvent(title = "   "))
    }

    @Test(expected = IllegalArgumentException::class)
    fun insertEvent_endBeforeStartThrows() = runTest {
        repository.insertEvent(
            sampleEvent(
                title = "Invalid Range",
                startTimeMillis = 2_000L,
                endTimeMillis = 1_000L
            )
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun updateEvent_zeroIdThrows() = runTest {
        repository.updateEvent(sampleEvent(id = 0L, title = "No ID"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun observeEventsInRange_invalidRangeThrows() {
        repository.observeEventsInRange(rangeStartMillis = 500L, rangeEndMillis = 100L)
    }

    @Test
    fun typeConverters_convertCalendarEventCategorySafely() {
        val converters = TejasTypeConverters()
        assertEquals("WORK", converters.fromCalendarEventCategory(CalendarEventCategory.WORK))
        assertEquals(
            CalendarEventCategory.MEETING,
            converters.toCalendarEventCategory("MEETING")
        )
        assertEquals(
            CalendarEventCategory.PERSONAL,
            converters.toCalendarEventCategory("UNKNOWN_VALUE")
        )
    }

    private fun sampleEvent(
        id: Long = 0L,
        title: String,
        description: String = "",
        startTimeMillis: Long = 1_000L,
        endTimeMillis: Long = 2_000L,
        isAllDay: Boolean = false,
        category: CalendarEventCategory = CalendarEventCategory.PERSONAL,
        location: String = "",
        reminderEnabled: Boolean = false,
        reminderMinutesBefore: Int = 10
    ) = CalendarEvent(
        id = id,
        title = title,
        description = description,
        startTimeMillis = startTimeMillis,
        endTimeMillis = endTimeMillis,
        isAllDay = isAllDay,
        category = category,
        location = location,
        reminderEnabled = reminderEnabled,
        reminderMinutesBefore = reminderMinutesBefore,
        createdAtMillis = 500L,
        updatedAtMillis = 500L
    )

    private class FakeCalendarEventDao : CalendarEventDao {
        private var nextId = 1L
        private val items = MutableStateFlow<List<CalendarEventEntity>>(emptyList())

        override fun observeEventsInRange(
            rangeStartMillis: Long,
            rangeEndMillis: Long
        ): Flow<List<CalendarEventEntity>> = items.map { list ->
            list.filter { it.endTimeMillis >= rangeStartMillis && it.startTimeMillis <= rangeEndMillis }
                .sortedWith(
                    compareByDescending<CalendarEventEntity> { it.isAllDay }
                        .thenBy { it.startTimeMillis }
                        .thenBy { it.id }
                )
        }

        override fun observeEventsForDate(
            dayStartMillis: Long,
            dayEndMillis: Long
        ): Flow<List<CalendarEventEntity>> = observeEventsInRange(dayStartMillis, dayEndMillis)

        override fun observeById(id: Long): Flow<CalendarEventEntity?> =
            items.map { list -> list.firstOrNull { it.id == id } }

        override suspend fun getById(id: Long): CalendarEventEntity? =
            items.value.firstOrNull { it.id == id }

        override suspend fun getUpcomingNotificationEvents(
            nowMillis: Long
        ): List<CalendarEventEntity> = items.value
            .filter { it.reminderEnabled && it.startTimeMillis >= nowMillis }
            .sortedWith(compareBy<CalendarEventEntity> { it.startTimeMillis }.thenBy { it.id })

        override suspend fun insert(event: CalendarEventEntity): Long {
            val assignedId = if (event.id == 0L) nextId++ else event.id
            val stored = event.copy(id = assignedId)
            items.value = items.value + stored
            return assignedId
        }

        override suspend fun update(event: CalendarEventEntity) {
            items.value = items.value.map { if (it.id == event.id) event else it }
        }

        override suspend fun delete(event: CalendarEventEntity) {
            deleteById(event.id)
        }

        override suspend fun deleteById(id: Long) {
            items.value = items.value.filterNot { it.id == id }
        }
    }

    private class RecordingCalendarScheduler : CalendarScheduler {
        val scheduledEvents = mutableListOf<CalendarEvent>()
        val cancelledIds = mutableListOf<Long>()

        override fun canScheduleExactAlarms(): Boolean = true

        override fun schedule(
            event: CalendarEvent,
            nowMillis: Long
        ): CalendarScheduleResult {
            scheduledEvents.add(event)
            return CalendarScheduleResult.Exact(event.startTimeMillis)
        }

        override fun cancel(eventId: Long) {
            cancelledIds.add(eventId)
        }
    }

    private class RecordingCalendarNotifier : CalendarNotifier {
        val cancelledIds = mutableListOf<Long>()

        override fun hasNotificationPermission(): Boolean = true

        override fun showCalendarNotification(event: CalendarEvent): Boolean = true

        override fun cancelNotification(eventId: Long) {
            cancelledIds.add(eventId)
        }
    }
}

