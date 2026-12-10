package com.prem.tejas.ui.screens.tasks

import com.prem.tejas.domain.model.Task
import com.prem.tejas.domain.model.TaskPriority
import com.prem.tejas.domain.repository.TaskRepository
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

@OptIn(ExperimentalCoroutinesApi::class)
class TaskViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRepository: FakeTaskRepository
    private lateinit var viewModel: TaskViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeRepository = FakeTaskRepository()
        viewModel = TaskViewModel(fakeRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun saveTask_withBlankTitle_setsValidationError() = runTest {
        val job = launch { viewModel.uiState.collect() }
        viewModel.onOpenCreateTask()
        viewModel.onEditorTitleChanged("   ")
        viewModel.onSaveTask()
        advanceUntilIdle()

        val editor = viewModel.uiState.value.editorState
        assertNotNull(editor?.titleError)
        assertEquals(0, viewModel.uiState.value.totalCount)
        job.cancel()
    }

    @Test
    fun createEditToggleFilterAndDeleteTask_worksEndToEnd() = runTest {
        val job = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        // Create
        viewModel.onOpenCreateTask()
        viewModel.onEditorTitleChanged("  Build TEJAS  ")
        viewModel.onEditorDescriptionChanged("  Phase 2 tasks  ")
        viewModel.onEditorPriorityChanged(TaskPriority.HIGH)
        viewModel.onSaveTask()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.editorState)
        assertEquals(1, viewModel.uiState.value.totalCount)
        assertEquals(1, viewModel.uiState.value.pendingCount)
        val created = viewModel.uiState.value.allTasks.first()
        assertEquals("Build TEJAS", created.title)
        assertEquals("Phase 2 tasks", created.description)
        assertEquals(TaskPriority.HIGH, created.priority)

        // Toggle completed
        viewModel.onToggleTaskCompleted(created)
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.pendingCount)
        assertEquals(1, viewModel.uiState.value.completedCount)
        assertTrue(viewModel.uiState.value.allTasks.first().isCompleted)

        // Filter Pending vs Completed
        viewModel.onFilterSelected(TaskFilter.PENDING)
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.visibleTasks.size)

        viewModel.onFilterSelected(TaskFilter.COMPLETED)
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.visibleTasks.size)

        // Edit existing task preserves completion & updates title
        val completedTask = viewModel.uiState.value.allTasks.first()
        viewModel.onOpenEditTask(completedTask)
        viewModel.onEditorTitleChanged("Build TEJAS v2")
        viewModel.onSaveTask()
        advanceUntilIdle()
        val updated = viewModel.uiState.value.allTasks.first()
        assertEquals(completedTask.id, updated.id)
        assertEquals("Build TEJAS v2", updated.title)
        assertTrue(updated.isCompleted)

        // Delete with confirmation
        viewModel.onRequestDeleteTask(updated)
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.taskPendingDeletion)
        viewModel.onConfirmDeleteTask()
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.totalCount)
        assertFalse(viewModel.uiState.value.isLoading)

        job.cancel()
    }

    @Test
    fun sortTasks_ordersPendingUpcomingAndHighPriorityFirst() {
        val completed = Task(1, "Done", isCompleted = true, priority = TaskPriority.HIGH, createdAtMillis = 1, updatedAtMillis = 100)
        val lowNoDue = Task(2, "Low", isCompleted = false, priority = TaskPriority.LOW, createdAtMillis = 1, updatedAtMillis = 50)
        val highNoDue = Task(3, "High", isCompleted = false, priority = TaskPriority.HIGH, createdAtMillis = 1, updatedAtMillis = 40)
        val dueSoon = Task(4, "Due Soon", isCompleted = false, priority = TaskPriority.MEDIUM, dueAtMillis = 1000L, createdAtMillis = 1, updatedAtMillis = 10)

        val sorted = TaskViewModel.sortTasks(listOf(completed, lowNoDue, highNoDue, dueSoon))
        assertEquals(listOf("Due Soon", "High", "Low", "Done"), sorted.map { it.title })
    }

    private class FakeTaskRepository : TaskRepository {
        private val tasksFlow = MutableStateFlow<List<Task>>(emptyList())
        private var nextId = 1L

        override fun observeTasks(): Flow<List<Task>> = tasksFlow
        override fun observePendingCount(): Flow<Int> =
            tasksFlow.map { list -> list.count { !it.isCompleted } }

        override suspend fun getTaskById(id: Long): Task? =
            tasksFlow.value.firstOrNull { it.id == id }

        override suspend fun upsertTask(task: Task): Long {
            val id = if (task.id == 0L) nextId++ else task.id
            val saved = task.copy(id = id)
            val current = tasksFlow.value.filterNot { it.id == id } + saved
            tasksFlow.value = current
            return id
        }

        override suspend fun setTaskCompleted(id: Long, completed: Boolean, updatedAtMillis: Long) {
            tasksFlow.value = tasksFlow.value.map {
                if (it.id == id) it.copy(isCompleted = completed, updatedAtMillis = updatedAtMillis) else it
            }
        }

        override suspend fun deleteTask(id: Long) {
            tasksFlow.value = tasksFlow.value.filterNot { it.id == id }
        }
    }
}

