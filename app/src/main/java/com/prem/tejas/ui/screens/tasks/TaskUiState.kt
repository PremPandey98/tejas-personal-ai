package com.prem.tejas.ui.screens.tasks

import androidx.compose.runtime.Immutable
import com.prem.tejas.domain.model.Task
import com.prem.tejas.domain.model.TaskPriority

enum class TaskFilter(val label: String) {
    ALL("All"),
    PENDING("Pending"),
    COMPLETED("Completed")
}

@Immutable
data class TaskEditorState(
    val editingTaskId: Long? = null,
    val title: String = "",
    val description: String = "",
    val priority: TaskPriority = TaskPriority.MEDIUM,
    val dueAtMillis: Long? = null,
    val createdAtMillis: Long? = null,
    val titleError: String? = null
) {
    val isEditing: Boolean get() = editingTaskId != null
}

@Immutable
data class TaskUiState(
    val isLoading: Boolean = true,
    val allTasks: List<Task> = emptyList(),
    val visibleTasks: List<Task> = emptyList(),
    val selectedFilter: TaskFilter = TaskFilter.ALL,
    val totalCount: Int = 0,
    val pendingCount: Int = 0,
    val completedCount: Int = 0,
    val editorState: TaskEditorState? = null,
    val taskPendingDeletion: Task? = null,
    val errorMessage: String? = null
)

sealed interface TaskUiEvent {
    data class ShowMessage(val message: String) : TaskUiEvent
}

