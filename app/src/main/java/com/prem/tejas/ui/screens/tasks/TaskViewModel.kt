package com.prem.tejas.ui.screens.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prem.tejas.domain.model.Task
import com.prem.tejas.domain.model.TaskPriority
import com.prem.tejas.domain.repository.TaskRepository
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
import javax.inject.Inject

@HiltViewModel
class TaskViewModel @Inject constructor(
    private val taskRepository: TaskRepository
) : ViewModel() {

    private val selectedFilter = MutableStateFlow(TaskFilter.ALL)
    private val editorState = MutableStateFlow<TaskEditorState?>(null)
    private val taskPendingDeletion = MutableStateFlow<Task?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)

    private val _events = MutableSharedFlow<TaskUiEvent>()
    val events: SharedFlow<TaskUiEvent> = _events.asSharedFlow()

    private val observedTasks = taskRepository.observeTasks()
        .catch { throwable ->
            errorMessage.value = throwable.message ?: "Unable to load tasks."
            emit(emptyList())
        }

    val uiState: StateFlow<TaskUiState> = combine(
        observedTasks,
        selectedFilter,
        editorState,
        taskPendingDeletion,
        errorMessage
    ) { tasks, filter, editor, pendingDelete, error ->
        val sorted = sortTasks(tasks)
        val pendingCount = sorted.count { !it.isCompleted }
        val completedCount = sorted.size - pendingCount
        val visible = when (filter) {
            TaskFilter.ALL -> sorted
            TaskFilter.PENDING -> sorted.filter { !it.isCompleted }
            TaskFilter.COMPLETED -> sorted.filter { it.isCompleted }
        }
        TaskUiState(
            isLoading = false,
            allTasks = sorted,
            visibleTasks = visible,
            selectedFilter = filter,
            totalCount = sorted.size,
            pendingCount = pendingCount,
            completedCount = completedCount,
            editorState = editor,
            taskPendingDeletion = pendingDelete,
            errorMessage = error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TaskUiState(isLoading = true)
    )

    fun onFilterSelected(filter: TaskFilter) {
        selectedFilter.value = filter
    }

    fun onOpenCreateTask() {
        editorState.value = TaskEditorState()
    }

    fun onOpenEditTask(task: Task) {
        editorState.value = TaskEditorState(
            editingTaskId = task.id,
            title = task.title,
            description = task.description,
            priority = task.priority,
            dueAtMillis = task.dueAtMillis,
            createdAtMillis = task.createdAtMillis
        )
    }

    fun onDismissEditor() {
        editorState.value = null
    }

    fun onEditorTitleChanged(title: String) {
        editorState.update { current ->
            current?.copy(title = title, titleError = null)
        }
    }

    fun onEditorDescriptionChanged(description: String) {
        editorState.update { current ->
            current?.copy(description = description)
        }
    }

    fun onEditorPriorityChanged(priority: TaskPriority) {
        editorState.update { current ->
            current?.copy(priority = priority)
        }
    }

    fun onEditorDueDateChanged(dueAtMillis: Long?) {
        editorState.update { current ->
            current?.copy(dueAtMillis = dueAtMillis)
        }
    }

    fun onSaveTask() {
        val current = editorState.value ?: return
        val trimmedTitle = current.title.trim()
        if (trimmedTitle.isEmpty()) {
            editorState.value = current.copy(titleError = "Task title cannot be empty.")
            return
        }

        val trimmedDescription = current.description.trim()
        val now = System.currentTimeMillis()
        val taskToSave = Task(
            id = current.editingTaskId ?: 0L,
            title = trimmedTitle,
            description = trimmedDescription,
            priority = current.priority,
            isCompleted = false,
            dueAtMillis = current.dueAtMillis,
            createdAtMillis = current.createdAtMillis ?: now,
            updatedAtMillis = now
        )

        viewModelScope.launch {
            runCatching {
                val existingCompleted = if (current.editingTaskId != null) {
                    taskRepository.getTaskById(current.editingTaskId)?.isCompleted ?: false
                } else {
                    false
                }
                taskRepository.upsertTask(taskToSave.copy(isCompleted = existingCompleted))
            }.onSuccess {
                editorState.value = null
                val msg = if (current.isEditing) "Task updated" else "Task created"
                _events.emit(TaskUiEvent.ShowMessage(msg))
            }.onFailure { throwable ->
                errorMessage.value = throwable.message ?: "Failed to save task."
            }
        }
    }

    fun onToggleTaskCompleted(task: Task) {
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            runCatching {
                taskRepository.setTaskCompleted(
                    id = task.id,
                    completed = !task.isCompleted,
                    updatedAtMillis = now
                )
            }.onSuccess {
                val msg = if (!task.isCompleted) "Task completed" else "Task reopened"
                _events.emit(TaskUiEvent.ShowMessage(msg))
            }.onFailure { throwable ->
                errorMessage.value = throwable.message ?: "Failed to update task."
            }
        }
    }

    fun onRequestDeleteTask(task: Task) {
        taskPendingDeletion.value = task
    }

    fun onDismissDeleteDialog() {
        taskPendingDeletion.value = null
    }

    fun onConfirmDeleteTask() {
        val target = taskPendingDeletion.value ?: return
        viewModelScope.launch {
            runCatching {
                taskRepository.deleteTask(target.id)
            }.onSuccess {
                taskPendingDeletion.value = null
                if (editorState.value?.editingTaskId == target.id) {
                    editorState.value = null
                }
                _events.emit(TaskUiEvent.ShowMessage("Task deleted"))
            }.onFailure { throwable ->
                taskPendingDeletion.value = null
                errorMessage.value = throwable.message ?: "Failed to delete task."
            }
        }
    }

    fun clearError() {
        errorMessage.value = null
    }

    companion object {
        fun sortTasks(tasks: List<Task>): List<Task> {
            return tasks.sortedWith(
                compareBy<Task>(
                    { it.isCompleted },
                    { if (!it.isCompleted) (it.dueAtMillis ?: Long.MAX_VALUE) else Long.MAX_VALUE },
                    { if (!it.isCompleted) -priorityRank(it.priority) else 0 },
                    { -it.updatedAtMillis }
                )
            )
        }

        private fun priorityRank(priority: TaskPriority): Int = when (priority) {
            TaskPriority.HIGH -> 3
            TaskPriority.MEDIUM -> 2
            TaskPriority.LOW -> 1
        }
    }
}

