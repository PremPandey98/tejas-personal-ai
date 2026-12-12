package com.prem.tejas.domain.timeline

import com.prem.tejas.domain.model.CalendarEvent
import com.prem.tejas.domain.model.Document
import com.prem.tejas.domain.model.DocumentFormatSupport
import com.prem.tejas.domain.model.GoalWithMilestones
import com.prem.tejas.domain.model.Habit
import com.prem.tejas.domain.model.HabitCompletion
import com.prem.tejas.domain.model.Note
import com.prem.tejas.domain.model.OcrDocumentSummary
import com.prem.tejas.domain.model.OcrStatus
import com.prem.tejas.domain.model.Reminder
import com.prem.tejas.domain.model.Task
import com.prem.tejas.domain.model.TimelineActivityEvent
import com.prem.tejas.domain.model.TimelineCategory
import com.prem.tejas.domain.model.TimelineDateSection
import com.prem.tejas.domain.model.TimelineItem
import com.prem.tejas.domain.model.TimelineNavigationTarget
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Pure domain aggregator that builds a chronological, deduplicated personal Timeline
 * from Knowledge Hub and Life Manager repositories without fabricating timestamps.
 */
object TimelineFeedBuilder {

    fun buildEvents(
        notes: List<Note> = emptyList(),
        documents: List<Document> = emptyList(),
        ocrSummaries: List<OcrDocumentSummary> = emptyList(),
        tasks: List<Task> = emptyList(),
        reminders: List<Reminder> = emptyList(),
        habits: List<Habit> = emptyList(),
        habitCompletions: List<HabitCompletion> = emptyList(),
        goals: List<GoalWithMilestones> = emptyList(),
        calendarEvents: List<CalendarEvent> = emptyList(),
        persistedEvents: List<TimelineItem> = emptyList()
    ): List<TimelineActivityEvent> {
        val events = ArrayList<TimelineActivityEvent>()
        val documentsById = documents.associateBy { it.id }
        val habitsById = habits.associateBy { it.id }

        // Notes (active + archived; exclude trashed notes)
        notes.asSequence()
            .filter { !it.isTrashed }
            .forEach { note ->
                val noteTitle = note.title.ifBlank { "Untitled Note" }
                val tagsSuffix = if (note.tags.isNotEmpty()) {
                    " • ${note.tags.take(2).joinToString(", ") { "#$it" }}"
                } else {
                    ""
                }
                val baseDescription = "${note.category.displayName}$tagsSuffix"

                if (note.createdAtMillis > 0L) {
                    events += TimelineActivityEvent(
                        id = "note_created_${note.id}",
                        title = "Note created: $noteTitle",
                        description = if (note.isArchived) "$baseDescription • Archived" else baseDescription,
                        category = TimelineCategory.NOTE,
                        occurredAtMillis = note.createdAtMillis,
                        sourceId = note.id,
                        navigationTarget = TimelineNavigationTarget.NoteEditor(note.id)
                    )
                }

                if (note.updatedAtMillis > note.createdAtMillis && note.updatedAtMillis > 0L) {
                    val stateNote = buildString {
                        append(note.category.displayName)
                        if (note.isPinned) append(" • Pinned")
                        if (note.isArchived) append(" • Archived")
                    }
                    events += TimelineActivityEvent(
                        id = "note_updated_${note.id}",
                        title = "Note updated: $noteTitle",
                        description = stateNote,
                        category = TimelineCategory.NOTE,
                        occurredAtMillis = note.updatedAtMillis,
                        sourceId = note.id,
                        navigationTarget = TimelineNavigationTarget.NoteEditor(note.id)
                    )
                }
            }

        // Documents
        documents.forEach { doc ->
            val ext = doc.fileExtension.uppercase().ifBlank { "FILE" }
            val navTarget = resolveDocumentTarget(doc)
            if (doc.importedAtMillis > 0L) {
                events += TimelineActivityEvent(
                    id = "doc_imported_${doc.id}",
                    title = "Document imported: ${doc.title}",
                    description = buildString {
                        append("$ext • ${doc.category.label}")
                        if (doc.isFileMissing) append(" • File missing")
                    },
                    category = TimelineCategory.DOCUMENT,
                    occurredAtMillis = doc.importedAtMillis,
                    sourceId = doc.id,
                    navigationTarget = navTarget
                )
            }

            if (doc.updatedAtMillis > doc.importedAtMillis && doc.updatedAtMillis > 0L) {
                events += TimelineActivityEvent(
                    id = "doc_updated_${doc.id}",
                    title = "Document updated: ${doc.title}",
                    description = "Metadata updated • ${doc.category.label}",
                    category = TimelineCategory.DOCUMENT,
                    occurredAtMillis = doc.updatedAtMillis,
                    sourceId = doc.id,
                    navigationTarget = navTarget
                )
            }
        }

        // OCR (paired with existing Document records)
        ocrSummaries.forEach { summary ->
            val doc = documentsById[summary.documentId] ?: return@forEach
            if (summary.updatedAtMillis <= 0L) return@forEach

            when (summary.status) {
                OcrStatus.COMPLETED -> {
                    val pageCount = summary.totalPages.coerceAtLeast(summary.processedPages)
                    val summaryText = if (pageCount > 0) {
                        "${summary.processedPages}/$pageCount pages recognized"
                    } else {
                        "Text extraction completed"
                    }
                    events += TimelineActivityEvent(
                        id = "ocr_completed_${summary.documentId}",
                        title = "OCR completed: ${doc.title}",
                        description = summaryText,
                        category = TimelineCategory.OCR,
                        occurredAtMillis = summary.updatedAtMillis,
                        sourceId = summary.documentId,
                        navigationTarget = TimelineNavigationTarget.OcrResult(summary.documentId)
                    )
                }
                OcrStatus.FAILED -> {
                    events += TimelineActivityEvent(
                        id = "ocr_failed_${summary.documentId}",
                        title = "OCR failed: ${doc.title}",
                        description = summary.errorMessage?.take(96) ?: "Text extraction could not complete",
                        category = TimelineCategory.OCR,
                        occurredAtMillis = summary.updatedAtMillis,
                        sourceId = summary.documentId,
                        navigationTarget = TimelineNavigationTarget.OcrResult(summary.documentId)
                    )
                }
                else -> Unit
            }
        }

        // Life Manager: Tasks
        tasks.forEach { task ->
            if (task.createdAtMillis > 0L) {
                events += TimelineActivityEvent(
                    id = "task_created_${task.id}",
                    title = "Task created: ${task.title}",
                    description = "Priority: ${task.priority.name.lowercase().replaceFirstChar { it.uppercase() }}",
                    category = TimelineCategory.TASK,
                    occurredAtMillis = task.createdAtMillis,
                    sourceId = task.id,
                    navigationTarget = TimelineNavigationTarget.Tasks
                )
            }
            if (task.isCompleted && task.updatedAtMillis > task.createdAtMillis && task.updatedAtMillis > 0L) {
                events += TimelineActivityEvent(
                    id = "task_completed_${task.id}",
                    title = "Task completed: ${task.title}",
                    description = "Marked done",
                    category = TimelineCategory.TASK,
                    occurredAtMillis = task.updatedAtMillis,
                    sourceId = task.id,
                    navigationTarget = TimelineNavigationTarget.Tasks
                )
            }
        }

        // Life Manager: Reminders
        reminders.forEach { reminder ->
            val timestamp = if (reminder.createdAtMillis > 0L) reminder.createdAtMillis else reminder.triggerAtMillis
            if (timestamp > 0L) {
                events += TimelineActivityEvent(
                    id = "reminder_${reminder.id}",
                    title = if (reminder.isCompleted) {
                        "Reminder completed: ${reminder.title}"
                    } else {
                        "Reminder scheduled: ${reminder.title}"
                    },
                    description = if (reminder.notes.isNotBlank()) reminder.notes.take(80) else "Reminder alert",
                    category = TimelineCategory.REMINDER,
                    occurredAtMillis = timestamp,
                    sourceId = reminder.id,
                    navigationTarget = TimelineNavigationTarget.Reminders
                )
            }
        }

        // Life Manager: Habits
        habits.forEach { habit ->
            if (habit.createdAtMillis > 0L) {
                events += TimelineActivityEvent(
                    id = "habit_created_${habit.id}",
                    title = "Habit created: ${habit.title}",
                    description = "Daily target: ${habit.schedule.dailyTarget}",
                    category = TimelineCategory.HABIT,
                    occurredAtMillis = habit.createdAtMillis,
                    sourceId = habit.id,
                    navigationTarget = TimelineNavigationTarget.Habits
                )
            }
        }

        habitCompletions.asSequence()
            .filter { it.isSatisfied && it.completedAtMillis > 0L }
            .forEach { completion ->
                val habit = habitsById[completion.habitId] ?: return@forEach
                events += TimelineActivityEvent(
                    id = "habit_completed_${completion.id}",
                    title = "Habit completed: ${habit.title}",
                    description = "Completed ${completion.completedCount}/${completion.targetCountSnapshot.coerceAtLeast(1)}",
                    category = TimelineCategory.HABIT,
                    occurredAtMillis = completion.completedAtMillis,
                    sourceId = habit.id,
                    navigationTarget = TimelineNavigationTarget.Habits
                )
            }

        // Life Manager: Goals & Milestones
        goals.forEach { item ->
            val goal = item.goal
            if (goal.createdAtMillis > 0L) {
                events += TimelineActivityEvent(
                    id = "goal_created_${goal.id}",
                    title = "Goal created: ${goal.title}",
                    description = "Status: ${goal.status.name.lowercase().replaceFirstChar { it.uppercase() }}",
                    category = TimelineCategory.GOAL,
                    occurredAtMillis = goal.createdAtMillis,
                    sourceId = goal.id,
                    navigationTarget = TimelineNavigationTarget.Goals
                )
            }
            item.milestones.forEach { milestone ->
                val completedAt = milestone.completedAtMillis
                if (milestone.isCompleted && completedAt != null && completedAt > 0L) {
                    events += TimelineActivityEvent(
                        id = "milestone_completed_${milestone.id}",
                        title = "Milestone completed: ${milestone.title}",
                        description = "Goal: ${goal.title}",
                        category = TimelineCategory.GOAL,
                        occurredAtMillis = completedAt,
                        sourceId = goal.id,
                        navigationTarget = TimelineNavigationTarget.Goals
                    )
                }
            }
        }

        // Life Manager: Calendar events
        calendarEvents.forEach { event ->
            val timestamp = if (event.createdAtMillis > 0L) event.createdAtMillis else event.startTimeMillis
            if (timestamp > 0L) {
                events += TimelineActivityEvent(
                    id = "calendar_${event.id}",
                    title = "Calendar event: ${event.title}",
                    description = if (event.location.isNotBlank()) event.location else event.category.name.lowercase().replaceFirstChar { it.uppercase() },
                    category = TimelineCategory.CALENDAR,
                    occurredAtMillis = timestamp,
                    sourceId = event.id,
                    navigationTarget = TimelineNavigationTarget.Calendar(event.id)
                )
            }
        }

        // Persisted Room timeline_events (if any)
        persistedEvents.forEach { item ->
            if (item.occurredAtMillis > 0L) {
                events += TimelineActivityEvent(
                    id = "db_event_${item.id}",
                    title = item.title,
                    description = item.description,
                    category = item.category,
                    occurredAtMillis = item.occurredAtMillis,
                    sourceId = item.id,
                    navigationTarget = null
                )
            }
        }

        return events
            .distinctBy { it.id }
            .sortedWith(
                compareByDescending<TimelineActivityEvent> { it.occurredAtMillis }
                    .thenBy { it.id }
            )
    }

    fun groupByDate(
        events: List<TimelineActivityEvent>,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<TimelineDateSection> {
        if (events.isEmpty()) return emptyList()

        val today: LocalDate = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val yesterday: LocalDate = today.minusDays(1)

        val todayEvents = mutableListOf<TimelineActivityEvent>()
        val yesterdayEvents = mutableListOf<TimelineActivityEvent>()
        val earlierEvents = mutableListOf<TimelineActivityEvent>()

        events.forEach { event ->
            val eventDate = Instant.ofEpochMilli(event.occurredAtMillis).atZone(zoneId).toLocalDate()
            when {
                !eventDate.isBefore(today) -> todayEvents += event
                eventDate == yesterday -> yesterdayEvents += event
                else -> earlierEvents += event
            }
        }

        return buildList {
            if (todayEvents.isNotEmpty()) {
                add(TimelineDateSection(id = "today", label = "Today", events = todayEvents))
            }
            if (yesterdayEvents.isNotEmpty()) {
                add(TimelineDateSection(id = "yesterday", label = "Yesterday", events = yesterdayEvents))
            }
            if (earlierEvents.isNotEmpty()) {
                add(TimelineDateSection(id = "earlier", label = "Earlier", events = earlierEvents))
            }
        }
    }

    fun resolveDocumentTarget(document: Document): TimelineNavigationTarget {
        return when (
            DocumentFormatSupport.resolveOpenMode(
                extension = document.fileExtension,
                mimeType = document.mimeType
            )
        ) {
            DocumentFormatSupport.OpenMode.PDF_VIEWER -> TimelineNavigationTarget.PdfDocument(document.id)
            DocumentFormatSupport.OpenMode.TEXT_PREVIEW -> TimelineNavigationTarget.TextDocument(document.id)
            DocumentFormatSupport.OpenMode.EXTERNAL_VIEWER -> TimelineNavigationTarget.ExternalDocument(document.id)
        }
    }
}

