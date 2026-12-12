package com.prem.tejas.ui.screens.timeline

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.prem.tejas.core.common.IoDispatcher
import com.prem.tejas.data.documents.DocumentExternalLauncher
import com.prem.tejas.data.documents.ExternalOpenResult
import com.prem.tejas.domain.model.CalendarEvent
import com.prem.tejas.domain.model.Document
import com.prem.tejas.domain.model.GoalWithMilestones
import com.prem.tejas.domain.model.Habit
import com.prem.tejas.domain.model.HabitCompletion
import com.prem.tejas.domain.model.Note
import com.prem.tejas.domain.model.OcrDocumentSummary
import com.prem.tejas.domain.model.Reminder
import com.prem.tejas.domain.model.Task
import com.prem.tejas.domain.model.TimelineActivityEvent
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
import com.prem.tejas.domain.timeline.TimelineFeedBuilder
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class TimelineViewModel @Inject constructor(
    private val noteRepository: NoteRepository,
    private val documentRepository: DocumentRepository,
    private val ocrRepository: OcrRepository,
    private val taskRepository: TaskRepository,
    private val reminderRepository: ReminderRepository,
    private val habitRepository: HabitRepository,
    private val goalRepository: GoalRepository,
    private val calendarRepository: CalendarRepository,
    private val timelineRepository: TimelineRepository,
    private val externalLauncher: DocumentExternalLauncher,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    private val selectedCategory = MutableStateFlow<TimelineCategory?>(null)
    private val _events = MutableSharedFlow<TimelineUiEvent>()
    val events: SharedFlow<TimelineUiEvent> = _events.asSharedFlow()

    private data class KnowledgeSnapshot(
        val notes: List<Note>,
        val documents: List<Document>,
        val ocrSummaries: List<OcrDocumentSummary>
    )

    private data class LifeManagerSnapshot(
        val tasks: List<Task>,
        val reminders: List<Reminder>,
        val habits: List<Habit>,
        val habitCompletions: List<HabitCompletion>,
        val goals: List<GoalWithMilestones>,
        val calendarEvents: List<CalendarEvent>,
        val persistedEvents: List<TimelineItem>
    )

    private val knowledgeFlow = combine(
        noteRepository.observeActiveNotes(),
        noteRepository.observeArchivedNotes(),
        documentRepository.observeDocuments(),
        ocrRepository.observeAllOcrStatuses()
    ) { activeNotes, archivedNotes, documents, ocrSummaries ->
        KnowledgeSnapshot(
            notes = activeNotes + archivedNotes,
            documents = documents,
            ocrSummaries = ocrSummaries
        )
    }

    private val habitGoalFlow = combine(
        habitRepository.observeActiveHabits(),
        habitRepository.observeCompletionsInRange(0L, Long.MAX_VALUE / 2),
        goalRepository.observeGoals(),
        calendarRepository.observeEventsInRange(0L, Long.MAX_VALUE / 2)
    ) { habits, completions, goals, calendarEvents ->
        Tuple4(habits, completions, goals, calendarEvents)
    }

    private val lifeManagerFlow = combine(
        taskRepository.observeTasks(),
        reminderRepository.observeReminders(),
        habitGoalFlow,
        timelineRepository.observeTimelineEvents()
    ) { tasks, reminders, habitGoals, persistedEvents ->
        LifeManagerSnapshot(
            tasks = tasks,
            reminders = reminders,
            habits = habitGoals.first,
            habitCompletions = habitGoals.second,
            goals = habitGoals.third,
            calendarEvents = habitGoals.fourth,
            persistedEvents = persistedEvents
        )
    }

    val uiState: StateFlow<TimelineUiState> = combine(
        knowledgeFlow,
        lifeManagerFlow,
        selectedCategory
    ) { knowledge, life, categoryFilter ->
        val allEvents = TimelineFeedBuilder.buildEvents(
            notes = knowledge.notes,
            documents = knowledge.documents,
            ocrSummaries = knowledge.ocrSummaries,
            tasks = life.tasks,
            reminders = life.reminders,
            habits = life.habits,
            habitCompletions = life.habitCompletions,
            goals = life.goals,
            calendarEvents = life.calendarEvents,
            persistedEvents = life.persistedEvents
        )
        val filtered = if (categoryFilter == null) {
            allEvents
        } else {
            allEvents.filter { it.category == categoryFilter }
        }
        TimelineUiState(
            isLoading = false,
            sections = TimelineFeedBuilder.groupByDate(filtered),
            totalCount = filtered.size,
            selectedCategory = categoryFilter
        )
    }
        .flowOn(ioDispatcher)
        .catch {
            emit(TimelineUiState(isLoading = false))
            _events.emit(TimelineUiEvent.ShowMessage("Unable to load timeline activities."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = TimelineUiState()
        )

    fun onCategorySelected(category: TimelineCategory?) {
        selectedCategory.value = category
    }

    fun onEventClicked(event: TimelineActivityEvent) {
        val target = event.navigationTarget ?: return
        viewModelScope.launch {
            when (target) {
                is TimelineNavigationTarget.NoteEditor -> {
                    val note = noteRepository.getNoteById(target.noteId)
                    if (note == null || note.isTrashed) {
                        _events.emit(TimelineUiEvent.ShowMessage("This note is no longer available."))
                    } else {
                        _events.emit(TimelineUiEvent.Navigate(target))
                    }
                }
                is TimelineNavigationTarget.PdfDocument -> {
                    val doc = documentRepository.getDocumentById(target.documentId)
                    when {
                        doc == null -> _events.emit(TimelineUiEvent.ShowMessage("This document is no longer available."))
                        doc.isFileMissing -> _events.emit(
                            TimelineUiEvent.ShowMessage("The file for \"${doc.title}\" is missing from private storage.")
                        )
                        else -> _events.emit(TimelineUiEvent.Navigate(target))
                    }
                }
                is TimelineNavigationTarget.TextDocument -> {
                    val doc = documentRepository.getDocumentById(target.documentId)
                    when {
                        doc == null -> _events.emit(TimelineUiEvent.ShowMessage("This document is no longer available."))
                        doc.isFileMissing -> _events.emit(
                            TimelineUiEvent.ShowMessage("The file for \"${doc.title}\" is missing from private storage.")
                        )
                        else -> _events.emit(TimelineUiEvent.Navigate(target))
                    }
                }
                is TimelineNavigationTarget.ExternalDocument -> {
                    val doc = documentRepository.getDocumentById(target.documentId)
                    if (doc == null) {
                        _events.emit(TimelineUiEvent.ShowMessage("This document is no longer available."))
                        return@launch
                    }
                    when (val result = externalLauncher.openDocumentExternally(doc)) {
                        ExternalOpenResult.Launched -> Unit
                        ExternalOpenResult.MissingFile -> _events.emit(
                            TimelineUiEvent.ShowMessage("The file for \"${doc.title}\" is missing from private storage.")
                        )
                        is ExternalOpenResult.NoCompatibleViewer -> _events.emit(
                            TimelineUiEvent.ShowMessage(
                                "No compatible viewer found for .${result.extension.uppercase()} files."
                            )
                        )
                        is ExternalOpenResult.Failed -> _events.emit(
                            TimelineUiEvent.ShowMessage(result.reason)
                        )
                    }
                }
                is TimelineNavigationTarget.OcrResult -> {
                    val doc = documentRepository.getDocumentById(target.documentId)
                    if (doc == null) {
                        _events.emit(TimelineUiEvent.ShowMessage("This document is no longer available."))
                    } else {
                        _events.emit(TimelineUiEvent.Navigate(target))
                    }
                }
                is TimelineNavigationTarget.Calendar -> {
                    val calEvent = calendarRepository.getEventById(target.eventId)
                    if (calEvent == null) {
                        _events.emit(TimelineUiEvent.ShowMessage("This calendar event is no longer available."))
                    } else {
                        _events.emit(TimelineUiEvent.Navigate(target))
                    }
                }
                TimelineNavigationTarget.Tasks,
                TimelineNavigationTarget.Reminders,
                TimelineNavigationTarget.Habits,
                TimelineNavigationTarget.Goals -> _events.emit(TimelineUiEvent.Navigate(target))
            }
        }
    }

    private data class Tuple4<A, B, C, D>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D
    )
}

