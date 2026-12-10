package com.prem.tejas.ui.screens.goals

import androidx.compose.runtime.Immutable
import com.prem.tejas.domain.calculator.GoalProgressSummary
import com.prem.tejas.domain.model.Goal
import com.prem.tejas.domain.model.GoalCategory
import com.prem.tejas.domain.model.GoalMilestone
import com.prem.tejas.domain.model.GoalProgressMode
import com.prem.tejas.domain.model.GoalStatus

enum class GoalFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    COMPLETED("Completed"),
    PAUSED("Paused")
}

@Immutable
data class GoalCardModel(
    val goal: Goal,
    val milestones: List<GoalMilestone>,
    val progress: GoalProgressSummary
)

@Immutable
data class GoalEditorState(
    val editingGoalId: Long? = null,
    val title: String = "",
    val description: String = "",
    val category: GoalCategory = GoalCategory.PERSONAL,
    val progressMode: GoalProgressMode = GoalProgressMode.MILESTONE,
    val manualProgress: Int = 0,
    val startEpochDay: Long = 0L,
    val targetEpochDay: Long? = null,
    val status: GoalStatus = GoalStatus.ACTIVE,
    val createdAtMillis: Long? = null,
    val titleError: String? = null,
    val dateError: String? = null,
    val isSaving: Boolean = false
) {
    val isEditing: Boolean get() = editingGoalId != null
}

@Immutable
data class MilestoneEditorState(
    val goalId: Long,
    val editingMilestoneId: Long? = null,
    val title: String = "",
    val sortOrder: Int = 0,
    val isCompleted: Boolean = false,
    val completedAtMillis: Long? = null,
    val titleError: String? = null,
    val isSaving: Boolean = false
) {
    val isEditing: Boolean get() = editingMilestoneId != null
}

@Immutable
data class GoalUiState(
    val isLoading: Boolean = true,
    val allGoals: List<GoalCardModel> = emptyList(),
    val visibleGoals: List<GoalCardModel> = emptyList(),
    val selectedFilter: GoalFilter = GoalFilter.ALL,
    val selectedCategory: GoalCategory? = null,
    val totalGoalsCount: Int = 0,
    val activeGoalsCount: Int = 0,
    val completedGoalsCount: Int = 0,
    val overdueGoalsCount: Int = 0,
    val averageProgressPercent: Int = 0,
    val upcomingTargetGoal: GoalCardModel? = null,
    val editorState: GoalEditorState? = null,
    val selectedGoal: GoalCardModel? = null,
    val milestoneEditorState: MilestoneEditorState? = null,
    val goalPendingDeletion: Goal? = null,
    val milestonePendingDeletion: GoalMilestone? = null,
    val errorMessage: String? = null
)

sealed interface GoalUiEvent {
    data class ShowMessage(val message: String) : GoalUiEvent
}

