package com.prem.tejas.ui.screens.goals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prem.tejas.domain.calculator.GoalProgressCalculator
import com.prem.tejas.domain.model.Goal
import com.prem.tejas.domain.model.GoalCategory
import com.prem.tejas.domain.model.GoalMilestone
import com.prem.tejas.domain.model.GoalProgressMode
import com.prem.tejas.domain.model.GoalStatus
import com.prem.tejas.domain.model.GoalWithMilestones
import com.prem.tejas.domain.repository.GoalRepository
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
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

@HiltViewModel
class GoalViewModel @Inject constructor(
    private val goalRepository: GoalRepository
) : ViewModel() {

    private val zoneId: ZoneId
        get() = ZoneId.systemDefault()

    private val selectedFilter = MutableStateFlow(GoalFilter.ALL)
    private val selectedCategory = MutableStateFlow<GoalCategory?>(null)
    private val editorState = MutableStateFlow<GoalEditorState?>(null)
    private val selectedGoalId = MutableStateFlow<Long?>(null)
    private val milestoneEditorState = MutableStateFlow<MilestoneEditorState?>(null)
    private val goalPendingDeletion = MutableStateFlow<Goal?>(null)
    private val milestonePendingDeletion = MutableStateFlow<GoalMilestone?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)

    private val _events = MutableSharedFlow<GoalUiEvent>()
    val events: SharedFlow<GoalUiEvent> = _events.asSharedFlow()

    private val goalsFlow = goalRepository.observeGoals()
        .catch { throwable ->
            errorMessage.value = throwable.message ?: "Unable to load goals."
            emit(emptyList())
        }

    private val filtersFlow = combine(
        selectedFilter,
        selectedCategory,
        selectedGoalId,
        errorMessage
    ) { filter, category, detailId, error ->
        GoalFilterBundle(
            filter = filter,
            category = category,
            detailId = detailId,
            error = error
        )
    }

    private val sheetsFlow = combine(
        editorState,
        milestoneEditorState,
        goalPendingDeletion,
        milestonePendingDeletion
    ) { editor, milestoneEditor, deleteGoal, deleteMilestone ->
        GoalSheetBundle(
            editor = editor,
            milestoneEditor = milestoneEditor,
            deleteGoal = deleteGoal,
            deleteMilestone = deleteMilestone
        )
    }

    val uiState: StateFlow<GoalUiState> = combine(
        goalsFlow,
        filtersFlow,
        sheetsFlow
    ) { goals, filters, sheets ->
        val todayEpochDay = LocalDate.now(zoneId).toEpochDay()
        val allModels = goals.map { buildGoalCardModel(it, todayEpochDay) }

        val visibleModels = allModels.filter { model ->
            val matchesFilter = when (filters.filter) {
                GoalFilter.ALL -> true
                GoalFilter.ACTIVE -> model.goal.status == GoalStatus.ACTIVE
                GoalFilter.COMPLETED -> model.goal.status == GoalStatus.COMPLETED
                GoalFilter.PAUSED -> model.goal.status == GoalStatus.PAUSED
            }
            val matchesCategory = filters.category == null || model.goal.category == filters.category
            matchesFilter && matchesCategory
        }

        val activeModels = allModels.filter { it.goal.status == GoalStatus.ACTIVE }
        val completedCount = allModels.count { it.goal.status == GoalStatus.COMPLETED }
        val overdueCount = activeModels.count { it.progress.isOverdue }
        val avgProgress = if (activeModels.isEmpty()) {
            if (allModels.isEmpty()) 0 else allModels.sumOf { it.progress.progressPercent } / allModels.size
        } else {
            activeModels.sumOf { it.progress.progressPercent } / activeModels.size
        }

        val upcomingTarget = activeModels
            .filter { it.goal.targetEpochDay != null && it.goal.targetEpochDay >= todayEpochDay }
            .minByOrNull { it.goal.targetEpochDay ?: Long.MAX_VALUE }

        val selectedGoal = filters.detailId?.let { id ->
            allModels.firstOrNull { it.goal.id == id }
        }

        GoalUiState(
            isLoading = false,
            allGoals = allModels,
            visibleGoals = visibleModels,
            selectedFilter = filters.filter,
            selectedCategory = filters.category,
            totalGoalsCount = allModels.size,
            activeGoalsCount = activeModels.size,
            completedGoalsCount = completedCount,
            overdueGoalsCount = overdueCount,
            averageProgressPercent = avgProgress,
            upcomingTargetGoal = upcomingTarget,
            editorState = sheets.editor,
            selectedGoal = selectedGoal,
            milestoneEditorState = sheets.milestoneEditor,
            goalPendingDeletion = sheets.deleteGoal,
            milestonePendingDeletion = sheets.deleteMilestone,
            errorMessage = filters.error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = GoalUiState(isLoading = true)
    )

    fun onFilterSelected(filter: GoalFilter) {
        selectedFilter.value = filter
    }

    fun onCategorySelected(category: GoalCategory?) {
        selectedCategory.value = if (selectedCategory.value == category) null else category
    }

    fun dismissError() {
        errorMessage.value = null
    }

    fun openGoalDetails(goalId: Long) {
        selectedGoalId.value = goalId
    }

    fun dismissGoalDetails() {
        selectedGoalId.value = null
    }

    fun openCreateGoal() {
        val todayEpochDay = LocalDate.now(zoneId).toEpochDay()
        editorState.value = GoalEditorState(
            startEpochDay = todayEpochDay,
            targetEpochDay = todayEpochDay + 30L
        )
    }

    fun openEditGoal(goal: Goal) {
        editorState.value = GoalEditorState(
            editingGoalId = goal.id,
            title = goal.title,
            description = goal.description,
            category = goal.category,
            progressMode = goal.progressMode,
            manualProgress = goal.manualProgress,
            startEpochDay = goal.startEpochDay,
            targetEpochDay = goal.targetEpochDay,
            status = goal.status,
            createdAtMillis = goal.createdAtMillis
        )
    }

    fun dismissGoalEditor() {
        editorState.value = null
    }

    fun onGoalTitleChanged(value: String) {
        editorState.update { current ->
            current?.copy(title = value, titleError = null)
        }
    }

    fun onGoalDescriptionChanged(value: String) {
        editorState.update { current ->
            current?.copy(description = value)
        }
    }

    fun onGoalCategoryChanged(category: GoalCategory) {
        editorState.update { current ->
            current?.copy(category = category)
        }
    }

    fun onGoalProgressModeChanged(mode: GoalProgressMode) {
        editorState.update { current ->
            current?.copy(progressMode = mode)
        }
    }

    fun onGoalManualProgressChanged(progress: Int) {
        editorState.update { current ->
            current?.copy(manualProgress = progress.coerceIn(0, 100))
        }
    }

    fun onGoalStartEpochDayChanged(epochDay: Long) {
        editorState.update { current ->
            current?.copy(startEpochDay = epochDay, dateError = null)
        }
    }

    fun onGoalTargetEpochDayChanged(epochDay: Long?) {
        editorState.update { current ->
            current?.copy(targetEpochDay = epochDay, dateError = null)
        }
    }

    fun saveGoal() {
        val current = editorState.value ?: return
        val trimmedTitle = current.title.trim()
        if (trimmedTitle.isEmpty()) {
            editorState.value = current.copy(titleError = "Goal title is required")
            return
        }
        val targetDay = current.targetEpochDay
        if (targetDay != null && targetDay < current.startEpochDay) {
            editorState.value = current.copy(
                dateError = "Target date must be on or after start date"
            )
            return
        }

        editorState.value = current.copy(isSaving = true, titleError = null, dateError = null)
        viewModelScope.launch {
            runCatching {
                val now = System.currentTimeMillis()
                val goal = Goal(
                    id = current.editingGoalId ?: 0L,
                    title = trimmedTitle,
                    description = current.description.trim(),
                    category = current.category,
                    status = current.status,
                    progressMode = current.progressMode,
                    manualProgress = current.manualProgress.coerceIn(0, 100),
                    startEpochDay = current.startEpochDay,
                    targetEpochDay = targetDay,
                    createdAtMillis = current.createdAtMillis ?: now,
                    updatedAtMillis = now
                )
                if (current.isEditing) {
                    goalRepository.updateGoal(goal)
                } else {
                    goalRepository.createGoal(goal)
                }
            }.onSuccess {
                editorState.value = null
                _events.emit(
                    GoalUiEvent.ShowMessage(
                        if (current.isEditing) "Goal updated" else "Goal created"
                    )
                )
            }.onFailure { throwable ->
                editorState.update { it?.copy(isSaving = false) }
                errorMessage.value = throwable.message ?: "Unable to save goal."
            }
        }
    }

    fun onMarkGoalCompleted(goal: Goal) {
        updateGoalStatus(goal.id, GoalStatus.COMPLETED, "Goal marked completed")
    }

    fun onReopenGoal(goal: Goal) {
        updateGoalStatus(goal.id, GoalStatus.ACTIVE, "Goal reopened")
    }

    fun onTogglePauseGoal(goal: Goal) {
        val nextStatus = if (goal.status == GoalStatus.PAUSED) {
            GoalStatus.ACTIVE
        } else {
            GoalStatus.PAUSED
        }
        val msg = if (nextStatus == GoalStatus.PAUSED) "Goal paused" else "Goal resumed"
        updateGoalStatus(goal.id, nextStatus, msg)
    }

    private fun updateGoalStatus(goalId: Long, status: GoalStatus, successMessage: String) {
        viewModelScope.launch {
            runCatching {
                goalRepository.setGoalStatus(goalId, status)
            }.onSuccess {
                _events.emit(GoalUiEvent.ShowMessage(successMessage))
            }.onFailure { throwable ->
                errorMessage.value = throwable.message ?: "Unable to update goal status."
            }
        }
    }

    fun onManualProgressStep(goal: Goal, delta: Int) {
        if (goal.progressMode != GoalProgressMode.MANUAL) return
        val nextProgress = (goal.manualProgress + delta).coerceIn(0, 100)
        if (nextProgress == goal.manualProgress) return
        viewModelScope.launch {
            runCatching {
                goalRepository.updateGoal(
                    goal.copy(
                        manualProgress = nextProgress,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                )
            }.onFailure { throwable ->
                errorMessage.value = throwable.message ?: "Unable to update progress."
            }
        }
    }

    fun requestDeleteGoal(goal: Goal) {
        goalPendingDeletion.value = goal
    }

    fun dismissDeleteGoal() {
        goalPendingDeletion.value = null
    }

    fun confirmDeleteGoal() {
        val target = goalPendingDeletion.value ?: return
        viewModelScope.launch {
            runCatching {
                goalRepository.deleteGoal(target.id)
            }.onSuccess {
                goalPendingDeletion.value = null
                if (selectedGoalId.value == target.id) {
                    selectedGoalId.value = null
                }
                _events.emit(GoalUiEvent.ShowMessage("Goal deleted"))
            }.onFailure { throwable ->
                goalPendingDeletion.value = null
                errorMessage.value = throwable.message ?: "Unable to delete goal."
            }
        }
    }

    fun openAddMilestone(goalId: Long) {
        val existingCount = uiState.value.allGoals
            .firstOrNull { it.goal.id == goalId }
            ?.milestones
            ?.size ?: 0
        milestoneEditorState.value = MilestoneEditorState(
            goalId = goalId,
            sortOrder = existingCount
        )
    }

    fun openEditMilestone(milestone: GoalMilestone) {
        milestoneEditorState.value = MilestoneEditorState(
            goalId = milestone.goalId,
            editingMilestoneId = milestone.id,
            title = milestone.title,
            sortOrder = milestone.sortOrder,
            isCompleted = milestone.isCompleted,
            completedAtMillis = milestone.completedAtMillis
        )
    }

    fun dismissMilestoneEditor() {
        milestoneEditorState.value = null
    }

    fun onMilestoneTitleChanged(value: String) {
        milestoneEditorState.update { current ->
            current?.copy(title = value, titleError = null)
        }
    }

    fun saveMilestone() {
        val current = milestoneEditorState.value ?: return
        val trimmedTitle = current.title.trim()
        if (trimmedTitle.isEmpty()) {
            milestoneEditorState.value = current.copy(titleError = "Milestone title is required")
            return
        }

        val existingMilestones = uiState.value.allGoals
            .firstOrNull { it.goal.id == current.goalId }
            ?.milestones
            .orEmpty()
        val hasDuplicate = existingMilestones.any { existing ->
            existing.id != current.editingMilestoneId &&
                existing.title.trim().equals(trimmedTitle, ignoreCase = true)
        }
        if (hasDuplicate) {
            milestoneEditorState.value = current.copy(
                titleError = "A milestone with this title already exists"
            )
            return
        }

        milestoneEditorState.value = current.copy(isSaving = true, titleError = null)
        viewModelScope.launch {
            runCatching {
                val milestone = GoalMilestone(
                    id = current.editingMilestoneId ?: 0L,
                    goalId = current.goalId,
                    title = trimmedTitle,
                    isCompleted = current.isCompleted,
                    sortOrder = current.sortOrder,
                    completedAtMillis = current.completedAtMillis
                )
                if (current.isEditing) {
                    goalRepository.updateMilestone(milestone)
                } else {
                    goalRepository.addMilestone(milestone)
                }
            }.onSuccess {
                milestoneEditorState.value = null
                _events.emit(
                    GoalUiEvent.ShowMessage(
                        if (current.isEditing) "Milestone updated" else "Milestone added"
                    )
                )
            }.onFailure { throwable ->
                milestoneEditorState.update { it?.copy(isSaving = false) }
                errorMessage.value = throwable.message ?: "Unable to save milestone."
            }
        }
    }

    fun onToggleMilestoneCompleted(milestone: GoalMilestone) {
        val nextCompleted = !milestone.isCompleted
        viewModelScope.launch {
            runCatching {
                goalRepository.setMilestoneCompleted(
                    milestoneId = milestone.id,
                    isCompleted = nextCompleted
                )
            }.onFailure { throwable ->
                errorMessage.value = throwable.message ?: "Unable to update milestone."
            }
        }
    }

    fun requestDeleteMilestone(milestone: GoalMilestone) {
        milestonePendingDeletion.value = milestone
    }

    fun dismissDeleteMilestone() {
        milestonePendingDeletion.value = null
    }

    fun confirmDeleteMilestone() {
        val target = milestonePendingDeletion.value ?: return
        viewModelScope.launch {
            runCatching {
                goalRepository.deleteMilestone(target.id)
            }.onSuccess {
                milestonePendingDeletion.value = null
                _events.emit(GoalUiEvent.ShowMessage("Milestone deleted"))
            }.onFailure { throwable ->
                milestonePendingDeletion.value = null
                errorMessage.value = throwable.message ?: "Unable to delete milestone."
            }
        }
    }

    private fun buildGoalCardModel(
        item: GoalWithMilestones,
        todayEpochDay: Long
    ): GoalCardModel {
        val sortedMilestones = item.milestones.sortedWith(
            compareBy<GoalMilestone> { it.sortOrder }.thenBy { it.id }
        )
        val summary = GoalProgressCalculator.calculateProgress(
            goal = item.goal,
            milestones = sortedMilestones,
            todayEpochDay = todayEpochDay
        )
        return GoalCardModel(
            goal = item.goal,
            milestones = sortedMilestones,
            progress = summary
        )
    }

    private data class GoalFilterBundle(
        val filter: GoalFilter,
        val category: GoalCategory?,
        val detailId: Long?,
        val error: String?
    )

    private data class GoalSheetBundle(
        val editor: GoalEditorState?,
        val milestoneEditor: MilestoneEditorState?,
        val deleteGoal: Goal?,
        val deleteMilestone: GoalMilestone?
    )
}

