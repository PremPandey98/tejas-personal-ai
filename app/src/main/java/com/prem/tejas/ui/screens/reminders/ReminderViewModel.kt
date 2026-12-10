package com.prem.tejas.ui.screens.reminders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prem.tejas.domain.model.Reminder
import com.prem.tejas.domain.model.ReminderRepeatRule
import com.prem.tejas.domain.repository.ReminderRepository
import com.prem.tejas.reminders.ReminderNotifier
import com.prem.tejas.reminders.ReminderScheduleResult
import com.prem.tejas.reminders.ReminderScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject

@HiltViewModel
class ReminderViewModel @Inject constructor(
    private val reminderRepository: ReminderRepository,
    private val alarmScheduler: ReminderScheduler,
    private val notificationManager: ReminderNotifier
) : ViewModel() {

    private val selectedFilter = MutableStateFlow(ReminderFilter.ALL)
    private val editorState = MutableStateFlow<ReminderEditorState?>(null)
    private val reminderPendingDeletion = MutableStateFlow<Reminder?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)
    private val hasNotificationPermission = MutableStateFlow(notificationManager.hasNotificationPermission())
    private val canScheduleExactAlarms = MutableStateFlow(alarmScheduler.canScheduleExactAlarms())

    private val _events = MutableSharedFlow<ReminderUiEvent>()
    val events: SharedFlow<ReminderUiEvent> = _events.asSharedFlow()

    private val observedReminders = reminderRepository.observeReminders()
        .catch { throwable ->
            errorMessage.value = throwable.message ?: "Unable to load reminders."
            emit(emptyList())
        }

    val uiState: StateFlow<ReminderUiState> = combine(
        observedReminders,
        selectedFilter,
        editorState,
        reminderPendingDeletion,
        errorMessage,
        hasNotificationPermission,
        canScheduleExactAlarms
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val reminders = values[0] as List<Reminder>
        val filter = values[1] as ReminderFilter
        val editor = values[2] as ReminderEditorState?
        val pendingDelete = values[3] as Reminder?
        val error = values[4] as String?
        val hasNotifPerm = values[5] as Boolean
        val canExact = values[6] as Boolean

        val now = System.currentTimeMillis()
        val sorted = sortReminders(reminders)
        val overdueCount = sorted.count { !it.isCompleted && it.triggerAtMillis <= now }
        val upcomingCount = sorted.count { !it.isCompleted && it.triggerAtMillis > now }
        val completedCount = sorted.count { it.isCompleted }

        val visible = when (filter) {
            ReminderFilter.ALL -> sorted
            ReminderFilter.UPCOMING -> sorted.filter { !it.isCompleted }
            ReminderFilter.COMPLETED -> sorted.filter { it.isCompleted }
        }

        ReminderUiState(
            isLoading = false,
            allReminders = sorted,
            visibleReminders = visible,
            selectedFilter = filter,
            totalCount = sorted.size,
            upcomingCount = upcomingCount,
            overdueCount = overdueCount,
            completedCount = completedCount,
            hasNotificationPermission = hasNotifPerm,
            canScheduleExactAlarms = canExact,
            editorState = editor,
            reminderPendingDeletion = pendingDelete,
            errorMessage = error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ReminderUiState(isLoading = true)
    )

    fun refreshPermissions() {
        hasNotificationPermission.value = notificationManager.hasNotificationPermission()
        canScheduleExactAlarms.value = alarmScheduler.canScheduleExactAlarms()
    }

    fun onFilterSelected(filter: ReminderFilter) {
        selectedFilter.value = filter
    }

    fun onOpenCreateReminder() {
        refreshPermissions()
        val defaultDateTime = LocalDateTime.now().plusMinutes(15).withSecond(0).withNano(0)
        editorState.value = ReminderEditorState(
            selectedDate = defaultDateTime.toLocalDate(),
            selectedTime = defaultDateTime.toLocalTime()
        )
    }

    fun onOpenEditReminder(reminder: Reminder) {
        refreshPermissions()
        val zdt = Instant.ofEpochMilli(reminder.triggerAtMillis)
            .atZone(ZoneId.systemDefault())
        editorState.value = ReminderEditorState(
            editingReminderId = reminder.id,
            title = reminder.title,
            notes = reminder.notes,
            selectedDate = zdt.toLocalDate(),
            selectedTime = zdt.toLocalTime().withSecond(0).withNano(0),
            repeatRule = reminder.repeatRule,
            createdAtMillis = reminder.createdAtMillis
        )
    }

    fun onDismissEditor() {
        editorState.value = null
    }

    fun onEditorTitleChanged(title: String) {
        editorState.update { it?.copy(title = title, titleError = null) }
    }

    fun onEditorNotesChanged(notes: String) {
        editorState.update { it?.copy(notes = notes) }
    }

    fun onEditorDateChanged(date: LocalDate) {
        editorState.update { it?.copy(selectedDate = date, dateTimeError = null) }
    }

    fun onEditorTimeChanged(time: LocalTime) {
        editorState.update { it?.copy(selectedTime = time, dateTimeError = null) }
    }

    fun onEditorRepeatRuleChanged(rule: ReminderRepeatRule) {
        editorState.update { it?.copy(repeatRule = rule) }
    }

    fun onSaveReminder() {
        val current = editorState.value ?: return
        val trimmedTitle = current.title.trim()
        if (trimmedTitle.isEmpty()) {
            editorState.value = current.copy(titleError = "Reminder title cannot be empty.")
            return
        }

        val now = System.currentTimeMillis()
        val triggerAtMillis = LocalDateTime.of(current.selectedDate, current.selectedTime)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

        if (triggerAtMillis <= now) {
            editorState.value = current.copy(
                dateTimeError = "Please choose a future date and time."
            )
            return
        }

        val trimmedNotes = current.notes.trim()
        viewModelScope.launch {
            runCatching {
                val existingCompleted = if (current.editingReminderId != null) {
                    reminderRepository.getReminderById(current.editingReminderId)?.isCompleted ?: false
                } else {
                    false
                }
                val reminder = Reminder(
                    id = current.editingReminderId ?: 0L,
                    title = trimmedTitle,
                    notes = trimmedNotes,
                    triggerAtMillis = triggerAtMillis,
                    isCompleted = existingCompleted,
                    repeatRule = current.repeatRule,
                    createdAtMillis = current.createdAtMillis ?: now
                )
                val savedId = reminderRepository.upsertReminder(reminder)
                val persisted = reminder.copy(id = if (reminder.id == 0L) savedId else reminder.id)
                val scheduleResult = alarmScheduler.schedule(persisted, nowMillis = now)
                persisted to scheduleResult
            }.onSuccess { (_, scheduleResult) ->
                editorState.value = null
                refreshPermissions()
                val msg = when (scheduleResult) {
                    is ReminderScheduleResult.Exact ->
                        if (current.isEditing) "Reminder updated (exact alarm set)" else "Reminder scheduled (exact alarm set)"
                    is ReminderScheduleResult.InexactFallback ->
                        "Reminder saved (inexact alarm — enable exact alarms for precise timing)"
                    ReminderScheduleResult.Cancelled -> "Reminder updated"
                    ReminderScheduleResult.SkippedPast -> "Reminder saved (past time skipped)"
                }
                _events.emit(ReminderUiEvent.ShowMessage(msg))
            }.onFailure { throwable ->
                errorMessage.value = throwable.message ?: "Failed to save reminder."
            }
        }
    }

    fun onToggleReminderCompleted(reminder: Reminder) {
        val newCompleted = !reminder.isCompleted
        viewModelScope.launch {
            runCatching {
                reminderRepository.setReminderCompleted(reminder.id, newCompleted)
                if (newCompleted) {
                    alarmScheduler.cancel(reminder.id)
                    notificationManager.cancelNotification(reminder.id)
                } else {
                    alarmScheduler.schedule(reminder.copy(isCompleted = false))
                }
            }.onSuccess {
                val msg = if (newCompleted) "Reminder completed" else "Reminder reopened"
                _events.emit(ReminderUiEvent.ShowMessage(msg))
            }.onFailure { throwable ->
                errorMessage.value = throwable.message ?: "Failed to update reminder."
            }
        }
    }

    fun onRequestDeleteReminder(reminder: Reminder) {
        reminderPendingDeletion.value = reminder
    }

    fun onDismissDeleteDialog() {
        reminderPendingDeletion.value = null
    }

    fun onConfirmDeleteReminder() {
        val target = reminderPendingDeletion.value ?: return
        viewModelScope.launch {
            runCatching {
                alarmScheduler.cancel(target.id)
                notificationManager.cancelNotification(target.id)
                reminderRepository.deleteReminder(target.id)
            }.onSuccess {
                reminderPendingDeletion.value = null
                if (editorState.value?.editingReminderId == target.id) {
                    editorState.value = null
                }
                _events.emit(ReminderUiEvent.ShowMessage("Reminder deleted"))
            }.onFailure { throwable ->
                reminderPendingDeletion.value = null
                errorMessage.value = throwable.message ?: "Failed to delete reminder."
            }
        }
    }

    fun clearError() {
        errorMessage.value = null
    }

    companion object {
        fun sortReminders(reminders: List<Reminder>): List<Reminder> {
            return reminders.sortedWith(
                compareBy<Reminder>(
                    { it.isCompleted },
                    { it.triggerAtMillis }
                )
            )
        }
    }
}
