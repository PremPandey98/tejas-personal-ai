package com.prem.tejas.ui.screens.calendar

import androidx.compose.runtime.Immutable
import com.prem.tejas.domain.model.CalendarEvent
import com.prem.tejas.domain.model.CalendarEventCategory
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

@Immutable
data class CalendarDayCell(
    val date: LocalDate,
    val isCurrentMonth: Boolean,
    val isToday: Boolean,
    val isSelected: Boolean,
    val eventCategories: List<CalendarEventCategory>,
    val eventCount: Int
)

@Immutable
data class CalendarEditorState(
    val editingEventId: Long? = null,
    val title: String = "",
    val description: String = "",
    val startDate: LocalDate = LocalDate.now(),
    val startTime: LocalTime = LocalTime.of(9, 0),
    val endDate: LocalDate = LocalDate.now(),
    val endTime: LocalTime = LocalTime.of(10, 0),
    val isAllDay: Boolean = false,
    val category: CalendarEventCategory = CalendarEventCategory.PERSONAL,
    val location: String = "",
    val reminderEnabled: Boolean = false,
    val reminderMinutesBefore: Int = 10,
    val createdAtMillis: Long? = null,
    val titleError: String? = null,
    val timeRangeError: String? = null,
    val isSaving: Boolean = false
) {
    val isEditing: Boolean get() = editingEventId != null
}

@Immutable
data class CalendarUiState(
    val isLoading: Boolean = true,
    val visibleMonth: YearMonth = YearMonth.now(),
    val selectedDate: LocalDate = LocalDate.now(),
    val today: LocalDate = LocalDate.now(),
    val monthGridCells: List<CalendarDayCell> = emptyList(),
    val selectedDayEvents: List<CalendarEvent> = emptyList(),
    val highlightedEventId: Long? = null,
    val editorState: CalendarEditorState? = null,
    val eventPendingDeletion: CalendarEvent? = null,
    val errorMessage: String? = null
)

sealed interface CalendarUiEvent {
    data class ShowMessage(val message: String) : CalendarUiEvent
}

object CalendarMonthGridBuilder {

    val WEEKDAYS: List<DayOfWeek> = listOf(
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY,
        DayOfWeek.SATURDAY,
        DayOfWeek.SUNDAY
    )

    fun gridRange(month: YearMonth): Pair<LocalDate, LocalDate> {
        val firstOfMonth = month.atDay(1)
        val lastOfMonth = month.atEndOfMonth()
        val gridStart = firstOfMonth.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val gridEnd = lastOfMonth.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
        return gridStart to gridEnd
    }

    fun buildMonthCells(
        month: YearMonth,
        selectedDate: LocalDate,
        today: LocalDate,
        events: List<CalendarEvent>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<CalendarDayCell> {
        val (gridStart, gridEnd) = gridRange(month)
        val eventsByDate = mutableMapOf<LocalDate, MutableList<CalendarEventCategory>>()

        for (event in events) {
            val eventStartDate = Instant.ofEpochMilli(event.startTimeMillis)
                .atZone(zoneId)
                .toLocalDate()
            val eventEndDate = Instant.ofEpochMilli(event.endTimeMillis)
                .atZone(zoneId)
                .toLocalDate()

            var cursor = maxOf(eventStartDate, gridStart)
            val clampedEnd = minOf(eventEndDate, gridEnd)
            while (!cursor.isAfter(clampedEnd)) {
                eventsByDate.getOrPut(cursor) { mutableListOf() }.add(event.category)
                cursor = cursor.plusDays(1)
            }
        }

        val cells = mutableListOf<CalendarDayCell>()
        var date = gridStart
        while (!date.isAfter(gridEnd)) {
            val categories = eventsByDate[date].orEmpty()
            cells.add(
                CalendarDayCell(
                    date = date,
                    isCurrentMonth = YearMonth.from(date) == month,
                    isToday = date == today,
                    isSelected = date == selectedDate,
                    eventCategories = categories.distinct().take(3),
                    eventCount = categories.size
                )
            )
            date = date.plusDays(1)
        }
        return cells
    }
}

