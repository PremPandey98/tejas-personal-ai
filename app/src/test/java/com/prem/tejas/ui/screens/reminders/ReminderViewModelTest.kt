package com.prem.tejas.ui.screens.reminders

import com.prem.tejas.domain.model.Reminder
import com.prem.tejas.domain.model.ReminderRepeatRule
import com.prem.tejas.domain.repository.ReminderRepository
import com.prem.tejas.reminders.ReminderNotifier
import com.prem.tejas.reminders.ReminderScheduleResult
import com.prem.tejas.reminders.ReminderScheduler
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

@OptIn(ExperimentalCoroutinesApi::class)
class ReminderViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRepository: FakeReminderRepository
    private lateinit var fakeScheduler: FakeReminderScheduler
    private lateinit var fakeNotifier: FakeReminderNotifier
    private lateinit var viewModel: ReminderViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeRepository = FakeReminderRepository()
        fakeScheduler = FakeReminderScheduler()
        fakeNotifier = FakeReminderNotifier()
        viewModel = ReminderViewModel(fakeRepository, fakeScheduler, fakeNotifier)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun saveReminder_blankTitleOrPastDate_setsValidationErrors() = runTest {
        val job = launch { viewModel.uiState.collect() }
        viewModel.onOpenCreateReminder()
        viewModel.onEditorTitleChanged("  ")
        viewModel.onSaveReminder()
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.editorState?.titleError)

        viewModel.onEditorTitleChanged("Valid Title")
        viewModel.onEditorDateChanged(LocalDate.now().minusDays(1))
        viewModel.onSaveReminder()
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.editorState?.dateTimeError)
        assertEquals(0, viewModel.uiState.value.totalCount)
        job.cancel()
    }

    @Test
    fun createEditToggleFilterAndDeleteReminder_schedulesAndCancelsAlarms() = runTest {
        val job = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        viewModel.onOpenCreateReminder()
        viewModel.onEditorTitleChanged("  Morning Standup  ")
        viewModel.onEditorNotesChanged("  Sync with team  ")
        viewModel.onEditorDateChanged(LocalDate.now().plusDays(1))
        viewModel.onEditorTimeChanged(LocalTime.of(9, 30))
        viewModel.onEditorRepeatRuleChanged(ReminderRepeatRule.DAILY)
        viewModel.onSaveReminder()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.editorState)
        assertEquals(1, viewModel.uiState.value.totalCount)
        assertEquals(1, viewModel.uiState.value.upcomingCount)
        val created = viewModel.uiState.value.allReminders.first()
        assertEquals("Morning Standup", created.title)
        assertEquals(ReminderRepeatRule.DAILY, created.repeatRule)
        assertTrue(fakeScheduler.scheduledIds.contains(created.id))

        // Complete cancels alarm
        viewModel.onToggleReminderCompleted(created)
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.completedCount)
        assertTrue(fakeScheduler.cancelledIds.contains(created.id))

        // Filter
        viewModel.onFilterSelected(ReminderFilter.COMPLETED)
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.visibleReminders.size)
        viewModel.onFilterSelected(ReminderFilter.UPCOMING)
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.visibleReminders.size)

        // Delete with confirmation
        viewModel.onRequestDeleteReminder(created)
        advanceUntilIdle()
        viewModel.onConfirmDeleteReminder()
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.totalCount)

        job.cancel()
    }

    private class FakeReminderRepository : ReminderRepository {
        private val flow = MutableStateFlow<List<Reminder>>(emptyList())
        private var nextId = 1L

        override fun observeReminders(): Flow<List<Reminder>> = flow
        override fun observeUpcomingCount(): Flow<Int> = flow.map { l -> l.count { !it.isCompleted } }
        override suspend fun getPendingReminders(): List<Reminder> = flow.value.filter { !it.isCompleted }
        override suspend fun getReminderById(id: Long): Reminder? = flow.value.firstOrNull { it.id == id }
        override suspend fun upsertReminder(reminder: Reminder): Long {
            val id = if (reminder.id == 0L) nextId++ else reminder.id
            val saved = reminder.copy(id = id)
            flow.value = flow.value.filterNot { it.id == id } + saved
            return id
        }
        override suspend fun setReminderCompleted(id: Long, completed: Boolean) {
            flow.value = flow.value.map { if (it.id == id) it.copy(isCompleted = completed) else it }
        }
        override suspend fun deleteReminder(id: Long) {
            flow.value = flow.value.filterNot { it.id == id }
        }
    }

    private class FakeReminderScheduler : ReminderScheduler {
        val scheduledIds = mutableListOf<Long>()
        val cancelledIds = mutableListOf<Long>()
        override fun canScheduleExactAlarms(): Boolean = true
        override fun schedule(reminder: Reminder, nowMillis: Long): ReminderScheduleResult {
            scheduledIds.add(reminder.id)
            return ReminderScheduleResult.Exact(reminder.triggerAtMillis)
        }
        override fun cancel(reminderId: Long) {
            cancelledIds.add(reminderId)
        }
    }

    private class FakeReminderNotifier : ReminderNotifier {
        override fun hasNotificationPermission(): Boolean = true
        override fun showReminderNotification(reminder: Reminder): Boolean = true
        override fun cancelNotification(reminderId: Long) {}
    }
}

