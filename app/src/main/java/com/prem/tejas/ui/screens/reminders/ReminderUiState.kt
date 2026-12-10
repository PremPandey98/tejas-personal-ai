package com.prem.tejas.ui.screens.reminders

import androidx.compose.runtime.Immutable
import com.prem.tejas.domain.model.Reminder
import com.prem.tejas.domain.model.ReminderRepeatRule
import java.time.LocalDate
import java.time.LocalTime

enum class ReminderFilter(val label: String) {
    ALL("All"),
    UPCOMING("Upcoming"),
    COMPLETED("Completed")
}

@Immutable
data class ReminderEditorState(
    val editingReminderId: Long? = null,
    val title: String = "",
    val notes: String = "",
    val selectedDate: LocalDate = LocalDate.now(),
    val selectedTime: LocalTime = LocalTime.now().plusMinutes(15).withSecond(0).withNano(0),
    val repeatRule: ReminderRepeatRule = ReminderRepeatRule.NONE,
    val createdAtMillis: Long? = null,
    val titleError: String? = null,
    val dateTimeError: String? = null
) {
    val isEditing: Boolean get() = editingReminderId != null
}

@Immutable
data class ReminderUiState(
    val isLoading: Boolean = true,
    val allReminders: List<Reminder> = emptyList(),
    val visibleReminders: List<Reminder> = emptyList(),
    val selectedFilter: ReminderFilter = ReminderFilter.ALL,
    val totalCount: Int = 0,
    val upcomingCount: Int = 0,
    val overdueCount: Int = 0,
    val completedCount: Int = 0,
    val hasNotificationPermission: Boolean = true,
    val canScheduleExactAlarms: Boolean = true,
    val editorState: ReminderEditorState? = null,
    val reminderPendingDeletion: Reminder? = null,
    val errorMessage: String? = null
)

sealed interface ReminderUiEvent {
    data class ShowMessage(val message: String) : ReminderUiEvent
}

