package com.prem.tejas.ui.screens.timeline

import android.net.Uri
import com.prem.tejas.data.documents.DocumentExternalLauncher
import com.prem.tejas.data.documents.ExternalOpenResult
import com.prem.tejas.domain.model.CalendarEvent
import com.prem.tejas.domain.model.Document
import com.prem.tejas.domain.model.DocumentCategory
import com.prem.tejas.domain.model.DocumentImportOutcome
import com.prem.tejas.domain.model.DocumentImportProgress
import com.prem.tejas.domain.model.Goal
import com.prem.tejas.domain.model.GoalMilestone
import com.prem.tejas.domain.model.GoalStatus
import com.prem.tejas.domain.model.GoalWithMilestones
import com.prem.tejas.domain.model.Habit
import com.prem.tejas.domain.model.HabitCompletion
import com.prem.tejas.domain.model.HabitDetails
import com.prem.tejas.domain.model.HabitSchedule
import com.prem.tejas.domain.model.HabitScheduleHistory
import com.prem.tejas.domain.model.Note
import com.prem.tejas.domain.model.OcrDocumentSummary
import com.prem.tejas.domain.model.OcrPageResult
import com.prem.tejas.domain.model.OcrStatus
import com.prem.tejas.domain.model.Reminder
import com.prem.tejas.domain.model.Task
import com.prem.tejas.domain.model.TimelineCategory
import com.prem.tejas.domain.model.TimelineItem
import com.prem.tejas.domain.model.TimelineNavigationTarget
import com.prem.tejas.domain.repository.CalendarRepository
import com.prem.tejas.domain.repository.DocumentRepository
import com.prem.tejas.domain.repository.GoalRepository
import com.prem.tejas.domain.repository.HabitRepository
import com.prem.tejas.domain.repository.NoteRepository
import com.prem.tejas.domain.repository.OcrRepository
import com.prem.tejas.domain.repository.ReminderRepository
import com.prem.tejas.domain.repository.TaskRepository
import com.prem.tejas.domain.repository.TimelineRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TimelineViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `combines repositories and filters by category`() = runTest(testDispatcher) {
        val now = System.currentTimeMillis()
        val noteRepo = FakeNoteRepository(
            listOf(Note(id = 1L, title = "Note A", content = "Body", createdAtMillis = now, updatedAtMillis = now))
        )
        val docRepo = FakeDocumentRepository(
            listOf(samplePdf(id = 2L, title = "Doc B", importedAt = now - 1000L))
        )
        val viewModel = buildViewModel(noteRepo = noteRepo, docRepo = docRepo)

        val collectJob = launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        assertEquals(2, viewModel.uiState.value.totalCount)
        assertEquals(listOf("Today"), viewModel.uiState.value.sections.map { it.label })

        viewModel.onCategorySelected(TimelineCategory.NOTE)
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.totalCount)
        assertEquals(TimelineCategory.NOTE, viewModel.uiState.value.sections.single().events.single().category)

        viewModel.onCategorySelected(null)
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.totalCount)

        collectJob.cancel()
    }

    @Test
    fun `tapping missing note or missing pdf file emits user message instead of navigating`() = runTest(testDispatcher) {
        val now = System.currentTimeMillis()
        val noteRepo = FakeNoteRepository(
            listOf(Note(id = 1L, title = "Gone", content = "Body", createdAtMillis = now, updatedAtMillis = now))
        )
        val docRepo = FakeDocumentRepository(
            listOf(samplePdf(id = 2L, title = "MissingPdf", importedAt = now - 1000L, isMissing = true))
        )
        val viewModel = buildViewModel(noteRepo = noteRepo, docRepo = docRepo)

        val collectJob = launch { viewModel.uiState.collect() }
        val emittedEvents = mutableListOf<TimelineUiEvent>()
        val eventsJob = launch { viewModel.events.collect { emittedEvents += it } }
        advanceUntilIdle()

        val noteEvent = viewModel.uiState.value.sections.first().events.first { it.category == TimelineCategory.NOTE }
        val pdfEvent = viewModel.uiState.value.sections.first().events.first { it.category == TimelineCategory.DOCUMENT }

        // Simulate note deleted right before user tap
        noteRepo.activeNotes.value = emptyList()
        viewModel.onEventClicked(noteEvent)
        viewModel.onEventClicked(pdfEvent)
        advanceUntilIdle()

        assertEquals(2, emittedEvents.size)
        assertTrue(emittedEvents.all { it is TimelineUiEvent.ShowMessage })

        eventsJob.cancel()
        collectJob.cancel()
    }

    @Test
    fun `tapping existing note pdf and ocr events emits matching navigation targets`() = runTest(testDispatcher) {
        val now = System.currentTimeMillis()
        val noteRepo = FakeNoteRepository(
            listOf(Note(id = 1L, title = "Keep", content = "Body", createdAtMillis = now - 2000L, updatedAtMillis = now - 2000L))
        )
        val docRepo = FakeDocumentRepository(
            listOf(samplePdf(id = 2L, title = "ValidPdf", importedAt = now - 1000L, isMissing = false))
        )
        val ocrRepo = FakeOcrRepository(
            listOf(OcrDocumentSummary(documentId = 2L, status = OcrStatus.COMPLETED, totalPages = 2, processedPages = 2, updatedAtMillis = now))
        )
        val viewModel = buildViewModel(noteRepo = noteRepo, docRepo = docRepo, ocrRepo = ocrRepo)

        val collectJob = launch { viewModel.uiState.collect() }
        val emittedEvents = mutableListOf<TimelineUiEvent>()
        val eventsJob = launch { viewModel.events.collect { emittedEvents += it } }
        advanceUntilIdle()

        val allEvents = viewModel.uiState.value.sections.flatMap { it.events }
        allEvents.forEach { viewModel.onEventClicked(it) }
        advanceUntilIdle()

        val targets = emittedEvents.filterIsInstance<TimelineUiEvent.Navigate>().map { it.target }
        assertEquals(
            listOf(
                TimelineNavigationTarget.OcrResult(2L),
                TimelineNavigationTarget.PdfDocument(2L),
                TimelineNavigationTarget.NoteEditor(1L)
            ),
            targets
        )

        eventsJob.cancel()
        collectJob.cancel()
    }

    @Test
    fun `tapping external office document uses launcher and reports missing viewer`() = runTest(testDispatcher) {
        val now = System.currentTimeMillis()
        val docx = Document(
            id = 5L,
            title = "Deck",
            originalFileName = "Deck.pptx",
            mimeType = "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            fileExtension = "pptx",
            category = DocumentCategory.WORK,
            fileSizeBytes = 2048L,
            sha256Hash = "h",
            localFilePath = "/tmp/Deck.pptx",
            sourceDisplayName = "Deck.pptx",
            importedAtMillis = now,
            updatedAtMillis = now
        )
        val viewModel = buildViewModel(
            docRepo = FakeDocumentRepository(listOf(docx)),
            externalLauncher = object : DocumentExternalLauncher {
                override fun openDocumentExternally(document: Document): ExternalOpenResult =
                    ExternalOpenResult.NoCompatibleViewer("pptx", document.mimeType)
            }
        )

        val collectJob = launch { viewModel.uiState.collect() }
        val emittedEvents = mutableListOf<TimelineUiEvent>()
        val eventsJob = launch { viewModel.events.collect { emittedEvents += it } }
        advanceUntilIdle()

        val docEvent = viewModel.uiState.value.sections.single().events.single()
        viewModel.onEventClicked(docEvent)
        advanceUntilIdle()

        assertTrue(emittedEvents.single() is TimelineUiEvent.ShowMessage)
        assertTrue((emittedEvents.single() as TimelineUiEvent.ShowMessage).message.contains("PPTX"))

        eventsJob.cancel()
        collectJob.cancel()
    }

    private fun buildViewModel(
        noteRepo: NoteRepository = FakeNoteRepository(),
        docRepo: DocumentRepository = FakeDocumentRepository(),
        ocrRepo: OcrRepository = FakeOcrRepository(),
        externalLauncher: DocumentExternalLauncher = object : DocumentExternalLauncher {
            override fun openDocumentExternally(document: Document): ExternalOpenResult = ExternalOpenResult.Launched
        }
    ): TimelineViewModel = TimelineViewModel(
        noteRepository = noteRepo,
        documentRepository = docRepo,
        ocrRepository = ocrRepo,
        taskRepository = FakeTaskRepository(),
        reminderRepository = FakeReminderRepository(),
        habitRepository = FakeHabitRepository(),
        goalRepository = FakeGoalRepository(),
        calendarRepository = FakeCalendarRepository(),
        timelineRepository = FakeTimelineRepository(),
        externalLauncher = externalLauncher,
        ioDispatcher = testDispatcher
    )

    private fun samplePdf(id: Long, title: String, importedAt: Long, isMissing: Boolean = false): Document = Document(
        id = id,
        title = title,
        originalFileName = "$title.pdf",
        mimeType = "application/pdf",
        fileExtension = "pdf",
        category = DocumentCategory.PERSONAL,
        fileSizeBytes = 1024L,
        sha256Hash = "hash_$id",
        localFilePath = "/tmp/$title.pdf",
        sourceDisplayName = "$title.pdf",
        importedAtMillis = importedAt,
        updatedAtMillis = importedAt,
        isFileMissing = isMissing
    )

    private class FakeNoteRepository(initial: List<Note> = emptyList()) : NoteRepository {
        val activeNotes = MutableStateFlow(initial)
        override fun observeActiveNotes(): Flow<List<Note>> = activeNotes
        override fun observePinnedNotes(): Flow<List<Note>> = flowOf(emptyList())
        override fun observeArchivedNotes(): Flow<List<Note>> = flowOf(emptyList())
        override fun observeTrashedNotes(): Flow<List<Note>> = flowOf(emptyList())
        override fun searchActiveNotes(query: String): Flow<List<Note>> = flowOf(emptyList())
        override suspend fun getNoteById(id: Long): Note? = activeNotes.value.firstOrNull { it.id == id }
        override suspend fun insertNote(note: Note): Long = 0L
        override suspend fun updateNote(note: Note) = Unit
        override suspend fun setPinned(id: Long, isPinned: Boolean, updatedAtMillis: Long) = Unit
        override suspend fun setArchived(id: Long, isArchived: Boolean, updatedAtMillis: Long) = Unit
        override suspend fun moveToTrash(id: Long, trashedAtMillis: Long) = Unit
        override suspend fun restoreFromTrash(id: Long, updatedAtMillis: Long) = Unit
        override suspend fun deletePermanently(id: Long) = Unit
    }

    private class FakeDocumentRepository(initial: List<Document> = emptyList()) : DocumentRepository {
        val docs = MutableStateFlow(initial)
        override fun observeDocuments(): Flow<List<Document>> = docs
        override suspend fun getDocumentById(id: Long): Document? = docs.value.firstOrNull { it.id == id }
        override suspend fun findBySha256(sha256Hash: String): Document? = null
        override suspend fun importDocuments(
            uris: List<Uri>,
            defaultCategory: DocumentCategory,
            onProgress: (DocumentImportProgress) -> Unit
        ): List<DocumentImportOutcome> = emptyList()
        override suspend fun renameDocument(id: Long, newTitle: String, updatedAtMillis: Long) = Unit
        override suspend fun updateCategory(id: Long, category: DocumentCategory, updatedAtMillis: Long) = Unit
        override suspend fun deleteDocument(id: Long) = Unit
        override suspend fun verifyFileAvailability(): Int = 0
    }

    private class FakeOcrRepository(initial: List<OcrDocumentSummary> = emptyList()) : OcrRepository {
        private val statuses = MutableStateFlow(initial)
        override fun observeAllOcrStatuses(): Flow<List<OcrDocumentSummary>> = statuses
        override fun observeOcrStatus(documentId: Long): Flow<OcrDocumentSummary?> = flowOf(null)
        override fun observeOcrPages(documentId: Long): Flow<List<OcrPageResult>> = flowOf(emptyList())
        override suspend fun startOcr(documentId: Long): Boolean = false
        override suspend fun cancelOcr(documentId: Long) = Unit
        override suspend fun retryOcr(documentId: Long): Boolean = false
        override suspend fun clearOcrResults(documentId: Long) = Unit
    }

    private class FakeTaskRepository : TaskRepository {
        override fun observeTasks(): Flow<List<Task>> = flowOf(emptyList())
        override fun observePendingCount(): Flow<Int> = flowOf(0)
        override suspend fun getTaskById(id: Long): Task? = null
        override suspend fun upsertTask(task: Task): Long = 0L
        override suspend fun setTaskCompleted(id: Long, completed: Boolean, updatedAtMillis: Long) = Unit
        override suspend fun deleteTask(id: Long) = Unit
    }

    private class FakeReminderRepository : ReminderRepository {
        override fun observeReminders(): Flow<List<Reminder>> = flowOf(emptyList())
        override fun observeUpcomingCount(): Flow<Int> = flowOf(0)
        override suspend fun getPendingReminders(): List<Reminder> = emptyList()
        override suspend fun getReminderById(id: Long): Reminder? = null
        override suspend fun upsertReminder(reminder: Reminder): Long = 0L
        override suspend fun setReminderCompleted(id: Long, completed: Boolean) = Unit
        override suspend fun deleteReminder(id: Long) = Unit
    }

    private class FakeHabitRepository : HabitRepository {
        override fun observeActiveHabits(): Flow<List<Habit>> = flowOf(emptyList())
        override fun observeArchivedHabits(): Flow<List<Habit>> = flowOf(emptyList())
        override fun observeHabitDetails(habitId: Long): Flow<HabitDetails?> = flowOf(null)
        override fun observeCompletionsInRange(startEpochDay: Long, endEpochDay: Long): Flow<List<HabitCompletion>> = flowOf(emptyList())
        override fun observeAllScheduleHistory(): Flow<List<HabitScheduleHistory>> = flowOf(emptyList())
        override suspend fun getHabitById(habitId: Long): Habit? = null
        override suspend fun createHabit(habit: Habit, effectiveFromEpochDay: Long): Long = 0L
        override suspend fun updateHabit(habit: Habit) = Unit
        override suspend fun changeHabitSchedule(habitId: Long, newSchedule: HabitSchedule, effectiveFromEpochDay: Long, updatedAtMillis: Long) = Unit
        override suspend fun setHabitArchived(habitId: Long, isArchived: Boolean, updatedAtMillis: Long) = Unit
        override suspend fun deleteHabit(habitId: Long) = Unit
        override suspend fun recordCompletion(habitId: Long, epochDay: Long, completedCount: Int, completedAtMillis: Long) = Unit
        override suspend fun incrementCompletion(habitId: Long, epochDay: Long, completedAtMillis: Long) = Unit
        override suspend fun removeCompletion(habitId: Long, epochDay: Long) = Unit
    }

    private class FakeGoalRepository : GoalRepository {
        override fun observeGoals(): Flow<List<GoalWithMilestones>> = flowOf(emptyList())
        override fun observeGoal(goalId: Long): Flow<GoalWithMilestones?> = flowOf(null)
        override suspend fun getGoalById(goalId: Long): GoalWithMilestones? = null
        override suspend fun createGoal(goal: Goal): Long = 0L
        override suspend fun updateGoal(goal: Goal) = Unit
        override suspend fun setGoalStatus(goalId: Long, status: GoalStatus, updatedAtMillis: Long) = Unit
        override suspend fun deleteGoal(goalId: Long) = Unit
        override suspend fun addMilestone(milestone: GoalMilestone): Long = 0L
        override suspend fun updateMilestone(milestone: GoalMilestone) = Unit
        override suspend fun reorderMilestones(goalId: Long, orderedMilestoneIds: List<Long>) = Unit
        override suspend fun setMilestoneCompleted(milestoneId: Long, isCompleted: Boolean, completedAtMillis: Long?) = Unit
        override suspend fun deleteMilestone(milestoneId: Long) = Unit
    }

    private class FakeCalendarRepository : CalendarRepository {
        override fun observeEventsInRange(rangeStartMillis: Long, rangeEndMillis: Long): Flow<List<CalendarEvent>> = flowOf(emptyList())
        override fun observeEventsForDate(dayStartMillis: Long, dayEndMillis: Long): Flow<List<CalendarEvent>> = flowOf(emptyList())
        override fun observeEventById(id: Long): Flow<CalendarEvent?> = flowOf(null)
        override suspend fun getEventById(id: Long): CalendarEvent? = null
        override suspend fun getUpcomingNotificationEvents(nowMillis: Long): List<CalendarEvent> = emptyList()
        override suspend fun insertEvent(event: CalendarEvent): Long = 0L
        override suspend fun updateEvent(event: CalendarEvent) = Unit
        override suspend fun deleteEvent(event: CalendarEvent) = Unit
        override suspend fun deleteEventById(id: Long) = Unit
    }

    private class FakeTimelineRepository : TimelineRepository {
        override fun observeTimelineEvents(): Flow<List<TimelineItem>> = flowOf(emptyList())
        override suspend fun insertEvent(event: TimelineItem): Long = 0L
        override suspend fun deleteEvent(id: Long) = Unit
        override suspend fun clearAllEvents() = Unit
    }
}

