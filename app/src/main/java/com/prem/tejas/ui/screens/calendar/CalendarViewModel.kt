package com.prem.tejas.ui.screens.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prem.tejas.domain.model.CalendarEvent
import com.prem.tejas.domain.model.CalendarEventCategory
import com.prem.tejas.domain.repository.CalendarRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val calendarRepository: CalendarRepository
) : ViewModel() {

    private val zoneId: ZoneId
        get() = ZoneId.systemDefault()

    private val visibleMonth = MutableStateFlow(YearMonth.now(zoneId))
    private val selectedDate = MutableStateFlow(LocalDate.now(zoneId))
    private val highlightedEventId = MutableStateFlow<Long?>(null)
    private val editorState = MutableStateFlow<CalendarEditorState?>(null)
    private val eventPendingDeletion = MutableStateFlow<CalendarEvent?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)

    private val _events = MutableSharedFlow<CalendarUiEvent>()
    val events: SharedFlow<CalendarUiEvent> = _events.asSharedFlow()

    private val monthEventsFlow = visibleMonth.flatMapLatest { month ->
        val (gridStart, gridEnd) = CalendarMonthGridBuilder.gridRange(month)
        val rangeStartMillis = gridStart.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val rangeEndMillis = gridEnd.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
        calendarRepository.observeEventsInRange(rangeStartMillis, rangeEndMillis)
            .catch { throwable ->
                errorMessage.value = throwable.message ?: "Unable to load month events."
                emit(emptyList())
            }
    }

    private val selectedDayEventsFlow = selectedDate.flatMapLatest { date ->
        val dayStartMillis = date.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val dayEndMillis = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L
        calendarRepository.observeEventsForDate(dayStartMillis, dayEndMillis)
            .catch { throwable ->
                errorMessage.value = throwable.message ?: "Unable to load day agenda."
                emit(emptyList())
            }
    }

    val uiState: StateFlow<CalendarUiState> = combine(
        visibleMonth,
        selectedDate,
        monthEventsFlow,
        selectedDayEventsFlow,
        highlightedEventId,
        editorState,
        eventPendingDeletion,
        errorMessage
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val month = values[0] as YearMonth
        val date = values[1] as LocalDate
        @Suppress("UNCHECKED_CAST")
        val monthEvents = values[2] as List<CalendarEvent>
        @Suppress("UNCHECKED_CAST")
        val dayEvents = values[3] as List<CalendarEvent>
        val highlightedId = values[4] as Long?
        val editor = values[5] as CalendarEditorState?
        val pendingDelete = values[6] as CalendarEvent?
        val error = values[7] as String?

        val today = LocalDate.now(zoneId)
        val sortedDayEvents = dayEvents.sortedWith(
            compareByDescending<CalendarEvent> { it.isAllDay }
                .thenBy { it.startTimeMillis }
                .thenBy { it.id }
        )

        CalendarUiState(
            isLoading = false,
            visibleMonth = month,
            selectedDate = date,
            today = today,
            monthGridCells = CalendarMonthGridBuilder.buildMonthCells(
                month = month,
                selectedDate = date,
                today = today,
                events = monthEvents,
                zoneId = zoneId
            ),
            selectedDayEvents = sortedDayEvents,
            highlightedEventId = highlightedId,
            editorState = editor,
            eventPendingDeletion = pendingDelete,
            errorMessage = error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CalendarUiState(isLoading = true)
    )

    fun onPreviousMonth() {
        visibleMonth.update { it.minusMonths(1) }
    }

    fun onNextMonth() {
        visibleMonth.update { it.plusMonths(1) }
    }

    fun onTodayClicked() {
        val today = LocalDate.now(zoneId)
        visibleMonth.value = YearMonth.from(today)
        selectedDate.value = today
    }

    fun onDateSelected(date: LocalDate) {
        selectedDate.value = date
        val monthOfDate = YearMonth.from(date)
        if (visibleMonth.value != monthOfDate) {
            visibleMonth.value = monthOfDate
        }
        highlightedEventId.value = null
    }

    fun onOpenCreateEvent() {
        val date = selectedDate.value
        val currentHour = LocalTime.now(zoneId).withMinute(0).withSecond(0).withNano(0)
        val startTime = if (currentHour.hour == 23) currentHour else currentHour.plusHours(1)
        val endDateTime = LocalDateTime.of(date, startTime).plusHours(1)
        editorState.value = CalendarEditorState(
            startDate = date,
            startTime = startTime,
            endDate = endDateTime.toLocalDate(),
            endTime = endDateTime.toLocalTime()
        )
    }

    fun onOpenEditEvent(event: CalendarEvent) {
        val currentZone = zoneId
        val startZoned = Instant.ofEpochMilli(event.startTimeMillis).atZone(currentZone)
        val endZoned = Instant.ofEpochMilli(event.endTimeMillis).atZone(currentZone)
        editorState.value = CalendarEditorState(
            editingEventId = event.id,
            title = event.title,
            description = event.description,
            startDate = startZoned.toLocalDate(),
            startTime = startZoned.toLocalTime().withSecond(0).withNano(0),
            endDate = endZoned.toLocalDate(),
            endTime = endZoned.toLocalTime().withSecond(0).withNano(0),
            isAllDay = event.isAllDay,
            category = event.category,
            location = event.location,
            reminderEnabled = event.reminderEnabled,
            reminderMinutesBefore = event.reminderMinutesBefore,
            createdAtMillis = event.createdAtMillis
        )
    }

    fun onDismissEditor() {
        editorState.value = null
    }

    fun onEditorTitleChanged(title: String) {
        editorState.update { it?.copy(title = title, titleError = null) }
    }

    fun onEditorDescriptionChanged(description: String) {
        editorState.update { it?.copy(description = description) }
    }

    fun onEditorStartDateChanged(startDate: LocalDate) {
        editorState.update { current ->
            if (current == null) return@update null
            val adjustedEndDate = if (current.endDate.isBefore(startDate)) startDate else current.endDate
            current.copy(startDate = startDate, endDate = adjustedEndDate, timeRangeError = null)
        }
    }

    fun onEditorStartTimeChanged(startTime: LocalTime) {
        editorState.update { current ->
            current?.copy(startTime = startTime, timeRangeError = null)
        }
    }

    fun onEditorEndDateChanged(endDate: LocalDate) {
        editorState.update { current ->
            current?.copy(endDate = endDate, timeRangeError = null)
        }
    }

    fun onEditorEndTimeChanged(endTime: LocalTime) {
        editorState.update { current ->
            current?.copy(endTime = endTime, timeRangeError = null)
        }
    }

    fun onEditorAllDayChanged(isAllDay: Boolean) {
        editorState.update { current ->
            current?.copy(isAllDay = isAllDay, timeRangeError = null)
        }
    }

    fun onEditorCategoryChanged(category: CalendarEventCategory) {
        editorState.update { it?.copy(category = category) }
    }

    fun onEditorLocationChanged(location: String) {
        editorState.update { it?.copy(location = location) }
    }

    fun onEditorReminderEnabledChanged(enabled: Boolean) {
        editorState.update { it?.copy(reminderEnabled = enabled) }
    }

    fun onEditorReminderMinutesChanged(minutesBefore: Int) {
        editorState.update { it?.copy(reminderMinutesBefore = minutesBefore.coerceAtLeast(0)) }
    }

    fun onSaveEvent() {
        val current = editorState.value ?: return
        val trimmedTitle = current.title.trim()
        if (trimmedTitle.isEmpty()) {
            editorState.value = current.copy(titleError = "Event title is required.")
            return
        }

        val currentZone = zoneId
        val startMillis: Long
        val endMillis: Long
        if (current.isAllDay) {
            if (current.endDate.isBefore(current.startDate)) {
                editorState.value = current.copy(
                    timeRangeError = "End date cannot be before start date."
                )
                return
            }
            startMillis = current.startDate.atStartOfDay(currentZone).toInstant().toEpochMilli()
            endMillis = current.endDate.plusDays(1).atStartOfDay(currentZone).toInstant().toEpochMilli() - 1L
        } else {
            startMillis = LocalDateTime.of(current.startDate, current.startTime)
                .atZone(currentZone)
                .toInstant()
                .toEpochMilli()
            endMillis = LocalDateTime.of(current.endDate, current.endTime)
                .atZone(currentZone)
                .toInstant()
                .toEpochMilli()
            if (endMillis < startMillis) {
                editorState.value = current.copy(
                    timeRangeError = "End time cannot be before start time."
                )
                return
            }
        }

        editorState.value = current.copy(isSaving = true)
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val event = CalendarEvent(
                id = current.editingEventId ?: 0L,
                title = trimmedTitle,
                description = current.description.trim(),
                startTimeMillis = startMillis,
                endTimeMillis = endMillis,
                isAllDay = current.isAllDay,
                category = current.category,
                location = current.location.trim(),
                reminderEnabled = current.reminderEnabled,
                reminderMinutesBefore = current.reminderMinutesBefore,
                createdAtMillis = current.createdAtMillis ?: now,
                updatedAtMillis = now
            )
            runCatching {
                if (current.isEditing) {
                    calendarRepository.updateEvent(event)
                } else {
                    calendarRepository.insertEvent(event)
                }
            }.onSuccess {
                editorState.value = null
                visibleMonth.value = YearMonth.from(current.startDate)
                selectedDate.value = current.startDate
                _events.emit(
                    CalendarUiEvent.ShowMessage(
                        if (current.isEditing) "Event updated" else "Event added"
                    )
                )
            }.onFailure { throwable ->
                editorState.update { it?.copy(isSaving = false) }
                errorMessage.value = throwable.message ?: "Unable to save event."
            }
        }
    }

    fun onRequestDeleteEvent(event: CalendarEvent) {
        eventPendingDeletion.value = event
    }

    fun onDismissDeleteDialog() {
        eventPendingDeletion.value = null
    }

    fun onConfirmDeleteEvent() {
        val target = eventPendingDeletion.value ?: return
        eventPendingDeletion.value = null
        editorState.value = null
        viewModelScope.launch {
            runCatching {
                calendarRepository.deleteEvent(target)
            }.onSuccess {
                _events.emit(CalendarUiEvent.ShowMessage("Event deleted"))
            }.onFailure { throwable ->
                errorMessage.value = throwable.message ?: "Unable to delete event."
            }
        }
    }

    fun onFocusEventFromNotification(eventId: Long) {
        if (eventId <= 0L) return
        viewModelScope.launch {
            runCatching {
                calendarRepository.getEventById(eventId)
            }.onSuccess { event ->
                if (event != null) {
                    val eventDate = Instant.ofEpochMilli(event.startTimeMillis)
                        .atZone(zoneId)
                        .toLocalDate()
                    visibleMonth.value = YearMonth.from(eventDate)
                    selectedDate.value = eventDate
                    highlightedEventId.value = event.id
                } else {
                    _events.emit(CalendarUiEvent.ShowMessage("Calendar event no longer exists."))
                }
            }.onFailure { throwable ->
                errorMessage.value = throwable.message ?: "Unable to open calendar event."
            }
        }
    }

    fun clearHighlightedEvent() {
        highlightedEventId.value = null
    }

    fun clearError() {
        errorMessage.value = null
    }
}

