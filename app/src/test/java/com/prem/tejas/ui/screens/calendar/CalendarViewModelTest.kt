package com.prem.tejas.ui.screens.calendar

import com.prem.tejas.domain.model.CalendarEvent
import com.prem.tejas.domain.model.CalendarEventCategory
import com.prem.tejas.domain.repository.CalendarRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRepository: FakeCalendarRepository
    private lateinit var viewModel: CalendarViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeRepository = FakeCalendarRepository()
        viewModel = CalendarViewModel(fakeRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun monthGridBuilder_alignsWeekdaysAndHandlesLeapYearFebruary() {
        // Dec 2026 starts on Tuesday -> cell[0] must be Monday Nov 30
        val dec2026 = CalendarMonthGridBuilder.buildMonthCells(
            month = YearMonth.of(2026, 12),
            selectedDate = LocalDate.of(2026, 12, 5),
            today = LocalDate.of(2026, 12, 5),
            events = emptyList()
        )
        assertEquals(0, dec2026.size % 7)
        assertEquals(DayOfWeek.MONDAY, dec2026.first().date.dayOfWeek)
        assertEquals(LocalDate.of(2026, 11, 30), dec2026.first().date)
        assertFalse(dec2026.first().isCurrentMonth)
        assertEquals(LocalDate.of(2026, 12, 1), dec2026[1].date)
        assertTrue(dec2026[1].isCurrentMonth)

        // Leap year February 2024 has 29 days
        val feb2024 = CalendarMonthGridBuilder.buildMonthCells(
            month = YearMonth.of(2024, 2),
            selectedDate = LocalDate.of(2024, 2, 29),
            today = LocalDate.of(2024, 2, 1),
            events = emptyList()
        )
        assertEquals(29, feb2024.count { it.isCurrentMonth })
        assertTrue(feb2024.any { it.date == LocalDate.of(2024, 2, 29) && it.isSelected })

        // Non-leap year February 2025 has 28 days
        val feb2025 = CalendarMonthGridBuilder.buildMonthCells(
            month = YearMonth.of(2025, 2),
            selectedDate = LocalDate.of(2025, 2, 1),
            today = LocalDate.of(2025, 2, 1),
            events = emptyList()
        )
        assertEquals(28, feb2025.count { it.isCurrentMonth })
    }

    @Test
    fun monthNavigationAndTodayShortcut_updatesVisibleMonthAndSelectedDate() = runTest {
        val collectJob = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        val initialMonth = YearMonth.now()
        assertEquals(initialMonth, viewModel.uiState.value.visibleMonth)

        viewModel.onNextMonth()
        advanceUntilIdle()
        assertEquals(initialMonth.plusMonths(1), viewModel.uiState.value.visibleMonth)

        viewModel.onPreviousMonth()
        viewModel.onPreviousMonth()
        advanceUntilIdle()
        assertEquals(initialMonth.minusMonths(1), viewModel.uiState.value.visibleMonth)

        viewModel.onTodayClicked()
        advanceUntilIdle()
        assertEquals(YearMonth.now(), viewModel.uiState.value.visibleMonth)
        assertEquals(LocalDate.now(), viewModel.uiState.value.selectedDate)

        collectJob.cancel()
    }

    @Test
    fun multiDayAndAllDayEvents_appearOnEveryOverlappingDateAndSortFirst() = runTest {
        val zoneId = ZoneId.systemDefault()
        val day1 = LocalDate.of(2026, 12, 10)
        val day2 = LocalDate.of(2026, 12, 11)
        val day3 = LocalDate.of(2026, 12, 12)

        // Multi-day timed event spanning Dec 10 09:00 -> Dec 12 18:00
        fakeRepository.insertEvent(
            CalendarEvent(
                title = "Summit",
                startTimeMillis = LocalDateTime.of(day1, LocalTime.of(9, 0))
                    .atZone(zoneId).toInstant().toEpochMilli(),
                endTimeMillis = LocalDateTime.of(day3, LocalTime.of(18, 0))
                    .atZone(zoneId).toInstant().toEpochMilli(),
                isAllDay = false,
                category = CalendarEventCategory.WORK,
                createdAtMillis = 100L,
                updatedAtMillis = 100L
            )
        )
        // Timed event on Dec 11 at 08:00 (starts earlier than Summit's original start)
        fakeRepository.insertEvent(
            CalendarEvent(
                title = "Breakfast",
                startTimeMillis = LocalDateTime.of(day2, LocalTime.of(8, 0))
                    .atZone(zoneId).toInstant().toEpochMilli(),
                endTimeMillis = LocalDateTime.of(day2, LocalTime.of(8, 30))
                    .atZone(zoneId).toInstant().toEpochMilli(),
                isAllDay = false,
                category = CalendarEventCategory.PERSONAL,
                createdAtMillis = 100L,
                updatedAtMillis = 100L
            )
        )
        // All-day event on Dec 11 (must sort first despite startTimeMillis being midnight)
        fakeRepository.insertEvent(
            CalendarEvent(
                title = "Company Holiday",
                startTimeMillis = day2.atStartOfDay(zoneId).toInstant().toEpochMilli(),
                endTimeMillis = day2.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L,
                isAllDay = true,
                category = CalendarEventCategory.OTHER,
                createdAtMillis = 100L,
                updatedAtMillis = 100L
            )
        )

        val collectJob = launch { viewModel.uiState.collect() }
        viewModel.onDateSelected(day2)
        advanceUntilIdle()

        val agenda = viewModel.uiState.value.selectedDayEvents
        assertEquals(listOf("Company Holiday", "Summit", "Breakfast"), agenda.map { it.title })

        val day1Cell = viewModel.uiState.value.monthGridCells.first { it.date == day1 }
        val day2Cell = viewModel.uiState.value.monthGridCells.first { it.date == day2 }
        val day3Cell = viewModel.uiState.value.monthGridCells.first { it.date == day3 }
        assertEquals(1, day1Cell.eventCount)
        assertEquals(3, day2Cell.eventCount)
        assertEquals(1, day3Cell.eventCount)

        collectJob.cancel()
    }

    @Test
    fun validation_rejectsBlankTitleAndInvalidTimeRange() = runTest {
        val collectJob = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        viewModel.onOpenCreateEvent()
        advanceUntilIdle()

        viewModel.onEditorTitleChanged("   ")
        viewModel.onSaveEvent()
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.editorState?.titleError)

        viewModel.onEditorTitleChanged("Valid Title")
        val today = LocalDate.of(2026, 12, 5)
        viewModel.onEditorStartDateChanged(today)
        viewModel.onEditorStartTimeChanged(LocalTime.of(14, 0))
        viewModel.onEditorEndDateChanged(today)
        viewModel.onEditorEndTimeChanged(LocalTime.of(13, 0))
        viewModel.onSaveEvent()
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.editorState?.timeRangeError)

        collectJob.cancel()
    }

    @Test
    fun createEditDelete_updatesRepositoryAndPreservesCreatedAt() = runTest {
        val collectJob = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        val date = LocalDate.of(2026, 12, 15)
        viewModel.onDateSelected(date)
        viewModel.onOpenCreateEvent()
        viewModel.onEditorTitleChanged("Design Review")
        viewModel.onEditorCategoryChanged(CalendarEventCategory.MEETING)
        viewModel.onEditorLocationChanged("Room B")
        viewModel.onEditorReminderEnabledChanged(true)
        viewModel.onEditorReminderMinutesChanged(15)
        viewModel.onSaveEvent()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.editorState)
        val created = viewModel.uiState.value.selectedDayEvents.single()
        assertEquals("Design Review", created.title)
        assertEquals(CalendarEventCategory.MEETING, created.category)
        assertEquals("Room B", created.location)
        assertTrue(created.reminderEnabled)
        assertEquals(15, created.reminderMinutesBefore)

        // Edit and verify ID + createdAtMillis preserved
        viewModel.onOpenEditEvent(created)
        viewModel.onEditorTitleChanged("Design Review v2")
        viewModel.onSaveEvent()
        advanceUntilIdle()

        val updated = viewModel.uiState.value.selectedDayEvents.single()
        assertEquals(created.id, updated.id)
        assertEquals(created.createdAtMillis, updated.createdAtMillis)
        assertEquals("Design Review v2", updated.title)

        // Delete with confirmation
        viewModel.onRequestDeleteEvent(updated)
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.eventPendingDeletion)

        viewModel.onConfirmDeleteEvent()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.selectedDayEvents.isEmpty())

        collectJob.cancel()
    }

    @Test
    fun notificationFocus_selectsEventDateAndHighlightsEvent() = runTest {
        val zoneId = ZoneId.systemDefault()
        val futureDate = LocalDate.of(2027, 1, 20)
        val id = fakeRepository.insertEvent(
            CalendarEvent(
                title = "Notified Event",
                startTimeMillis = LocalDateTime.of(futureDate, LocalTime.of(11, 0))
                    .atZone(zoneId).toInstant().toEpochMilli(),
                endTimeMillis = LocalDateTime.of(futureDate, LocalTime.of(12, 0))
                    .atZone(zoneId).toInstant().toEpochMilli(),
                createdAtMillis = 100L,
                updatedAtMillis = 100L
            )
        )

        val collectJob = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        viewModel.onFocusEventFromNotification(id)
        advanceUntilIdle()

        assertEquals(YearMonth.of(2027, 1), viewModel.uiState.value.visibleMonth)
        assertEquals(futureDate, viewModel.uiState.value.selectedDate)
        assertEquals(id, viewModel.uiState.value.highlightedEventId)

        collectJob.cancel()
    }

    private class FakeCalendarRepository : CalendarRepository {
        private var nextId = 1L
        private val items = MutableStateFlow<List<CalendarEvent>>(emptyList())

        override fun observeEventsInRange(
            rangeStartMillis: Long,
            rangeEndMillis: Long
        ): Flow<List<CalendarEvent>> = items.map { list ->
            list.filter { it.endTimeMillis >= rangeStartMillis && it.startTimeMillis <= rangeEndMillis }
                .sortedWith(
                    compareByDescending<CalendarEvent> { it.isAllDay }
                        .thenBy { it.startTimeMillis }
                        .thenBy { it.id }
                )
        }

        override fun observeEventsForDate(
            dayStartMillis: Long,
            dayEndMillis: Long
        ): Flow<List<CalendarEvent>> = observeEventsInRange(dayStartMillis, dayEndMillis)

        override fun observeEventById(id: Long): Flow<CalendarEvent?> =
            items.map { list -> list.firstOrNull { it.id == id } }

        override suspend fun getEventById(id: Long): CalendarEvent? =
            items.value.firstOrNull { it.id == id }

        override suspend fun getUpcomingNotificationEvents(nowMillis: Long): List<CalendarEvent> =
            items.value.filter { it.reminderEnabled && it.startTimeMillis >= nowMillis }

        override suspend fun insertEvent(event: CalendarEvent): Long {
            val id = nextId++
            items.value = items.value + event.copy(id = id)
            return id
        }

        override suspend fun updateEvent(event: CalendarEvent) {
            items.value = items.value.map { if (it.id == event.id) event else it }
        }

        override suspend fun deleteEvent(event: CalendarEvent) {
            deleteEventById(event.id)
        }

        override suspend fun deleteEventById(id: Long) {
            items.value = items.value.filterNot { it.id == id }
        }
    }
}

