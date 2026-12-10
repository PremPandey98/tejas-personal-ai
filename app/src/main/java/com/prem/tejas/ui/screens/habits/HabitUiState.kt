package com.prem.tejas.ui.screens.habits

import androidx.compose.runtime.Immutable
import com.prem.tejas.domain.calculator.HabitStreakStats
import com.prem.tejas.domain.model.Habit
import com.prem.tejas.domain.model.HabitCategory
import com.prem.tejas.domain.model.HabitScheduleType
import java.time.DayOfWeek
import java.time.LocalDate

enum class HabitFilter(val label: String) {
    ALL("All"),
    TODAY("Today"),
    COMPLETED("Done"),
    PENDING("Pending"),
    ARCHIVED("Archived")
}

enum class HabitDayStatus {
    COMPLETED,
    MISSED,
    REST,
    PENDING_TODAY,
    BEFORE_START
}

@Immutable
data class HabitDayHistoryItem(
    val date: LocalDate,
    val status: HabitDayStatus,
    val completedCount: Int,
    val targetCount: Int
)

@Immutable
data class HabitCardModel(
    val habit: Habit,
    val stats: HabitStreakStats,
    val sevenDayHistory: List<HabitDayHistoryItem>
)

@Immutable
data class HabitEditorState(
    val editingHabitId: Long? = null,
    val title: String = "",
    val description: String = "",
    val category: HabitCategory = HabitCategory.HEALTH,
    val scheduleType: HabitScheduleType = HabitScheduleType.DAILY,
    val selectedWeekdays: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
    val dailyTarget: Int = 1,
    val createdAtMillis: Long? = null,
    val titleError: String? = null,
    val scheduleError: String? = null,
    val isSaving: Boolean = false
) {
    val isEditing: Boolean get() = editingHabitId != null
}

@Immutable
data class HabitUiState(
    val isLoading: Boolean = true,
    val activeHabits: List<HabitCardModel> = emptyList(),
    val archivedHabits: List<Habit> = emptyList(),
    val visibleHabits: List<HabitCardModel> = emptyList(),
    val selectedFilter: HabitFilter = HabitFilter.ALL,
    val selectedCategory: HabitCategory? = null,
    val completedTodayCount: Int = 0,
    val scheduledTodayCount: Int = 0,
    val dailyProgressFraction: Float = 0f,
    val averageWeeklyPercent: Int = 0,
    val bestCurrentStreak: Int = 0,
    val editorState: HabitEditorState? = null,
    val historyHabit: HabitCardModel? = null,
    val habitPendingDeletion: Habit? = null,
    val errorMessage: String? = null
)

sealed interface HabitUiEvent {
    data class ShowMessage(val message: String) : HabitUiEvent
}

