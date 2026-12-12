package com.prem.tejas.domain.timeline

import com.prem.tejas.domain.model.CalendarEvent
import com.prem.tejas.domain.model.CalendarEventCategory
import com.prem.tejas.domain.model.Document
import com.prem.tejas.domain.model.DocumentCategory
import com.prem.tejas.domain.model.Goal
import com.prem.tejas.domain.model.GoalCategory
import com.prem.tejas.domain.model.GoalMilestone
import com.prem.tejas.domain.model.GoalStatus
import com.prem.tejas.domain.model.GoalWithMilestones
import com.prem.tejas.domain.model.Habit
import com.prem.tejas.domain.model.HabitCategory
import com.prem.tejas.domain.model.HabitCompletion
import com.prem.tejas.domain.model.Note
import com.prem.tejas.domain.model.NoteCategory
import com.prem.tejas.domain.model.OcrDocumentSummary
import com.prem.tejas.domain.model.OcrStatus
import com.prem.tejas.domain.model.Reminder
import com.prem.tejas.domain.model.Task
import com.prem.tejas.domain.model.TaskPriority
import com.prem.tejas.domain.model.TimelineCategory
import com.prem.tejas.domain.model.TimelineItem
import com.prem.tejas.domain.model.TimelineNavigationTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class TimelineFeedBuilderTest {

    @Test
    fun `empty inputs produce empty timeline and empty groups`() {
        val events = TimelineFeedBuilder.buildEvents()
        val sections = TimelineFeedBuilder.groupByDate(events)

        assertTrue(events.isEmpty())
        assertTrue(sections.isEmpty())
    }

    @Test
    fun `note created and updated map accurately and exclude trashed notes`() {
        val createdNote = Note(
            id = 1L,
            title = "Clean Architecture",
            content = "Body",
            category = NoteCategory.STUDY,
            tags = listOf("kotlin"),
            createdAtMillis = 1_000L,
            updatedAtMillis = 1_000L
        )
        val updatedNote = Note(
            id = 2L,
            title = "Roadmap",
            content = "Updated body",
            category = NoteCategory.WORK,
            isPinned = true,
            createdAtMillis = 2_000L,
            updatedAtMillis = 5_000L
        )
        val trashedNote = Note(
            id = 3L,
            title = "Deleted",
            content = "Trash",
            isTrashed = true,
            trashedAtMillis = 6_000L,
            createdAtMillis = 1_500L,
            updatedAtMillis = 6_000L
        )

        val events = TimelineFeedBuilder.buildEvents(
            notes = listOf(createdNote, updatedNote, trashedNote)
        )

        assertEquals(3, events.size)
        assertEquals(listOf("note_updated_2", "note_created_2", "note_created_1"), events.map { it.id })
        assertEquals(TimelineNavigationTarget.NoteEditor(2L), events[0].navigationTarget)
        assertTrue(events[0].description.contains("Pinned"))
        assertEquals(TimelineCategory.NOTE, events[0].category)
    }

    @Test
    fun `documents and ocr map navigation targets and ignore orphaned or incomplete ocr`() {
        val pdfDoc = sampleDoc(id = 10L, title = "Invoice", ext = "pdf", mime = "application/pdf", importedAt = 1_000L, updatedAt = 1_000L)
        val txtDoc = sampleDoc(id = 11L, title = "Notes", ext = "txt", mime = "text/plain", importedAt = 2_000L, updatedAt = 4_000L)
        val docxDoc = sampleDoc(
            id = 12L,
            title = "Report",
            ext = "docx",
            mime = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            importedAt = 3_000L,
            updatedAt = 3_000L
        )

        val ocrCompleted = OcrDocumentSummary(
            documentId = 10L,
            status = OcrStatus.COMPLETED,
            totalPages = 3,
            processedPages = 3,
            updatedAtMillis = 6_000L
        )
        val ocrFailed = OcrDocumentSummary(
            documentId = 11L,
            status = OcrStatus.FAILED,
            errorMessage = "Unsupported image",
            updatedAtMillis = 5_000L
        )
        val ocrOrphan = OcrDocumentSummary(
            documentId = 999L,
            status = OcrStatus.COMPLETED,
            totalPages = 1,
            processedPages = 1,
            updatedAtMillis = 7_000L
        )
        val ocrQueued = OcrDocumentSummary(
            documentId = 12L,
            status = OcrStatus.QUEUED,
            updatedAtMillis = 8_000L
        )

        val events = TimelineFeedBuilder.buildEvents(
            documents = listOf(pdfDoc, txtDoc, docxDoc),
            ocrSummaries = listOf(ocrCompleted, ocrFailed, ocrOrphan, ocrQueued)
        )

        assertEquals(
            listOf(
                "ocr_completed_10",
                "ocr_failed_11",
                "doc_updated_11",
                "doc_imported_12",
                "doc_imported_11",
                "doc_imported_10"
            ),
            events.map { it.id }
        )
        assertEquals(TimelineNavigationTarget.OcrResult(10L), events[0].navigationTarget)
        assertEquals(TimelineNavigationTarget.ExternalDocument(12L), events[3].navigationTarget)
        assertEquals(TimelineNavigationTarget.TextDocument(11L), events[4].navigationTarget)
        assertEquals(TimelineNavigationTarget.PdfDocument(10L), events[5].navigationTarget)
    }

    @Test
    fun `duplicate source records are deduplicated and ordered chronologically descending`() {
        val note = Note(
            id = 5L,
            title = "Shared",
            content = "Content",
            createdAtMillis = 10_000L,
            updatedAtMillis = 20_000L
        )

        val events = TimelineFeedBuilder.buildEvents(notes = listOf(note, note))

        assertEquals(2, events.size)
        assertEquals(listOf("note_updated_5", "note_created_5"), events.map { it.id })
        assertTrue(events[0].occurredAtMillis >= events[1].occurredAtMillis)
    }

    @Test
    fun `date grouping separates Today Yesterday and Earlier accurately`() {
        val zone = ZoneId.of("UTC")
        val now = ZonedDateTime.of(2026, 12, 12, 14, 0, 0, 0, zone).toInstant().toEpochMilli()
        val todayMs = ZonedDateTime.of(2026, 12, 12, 9, 30, 0, 0, zone).toInstant().toEpochMilli()
        val yesterdayMs = ZonedDateTime.of(2026, 12, 11, 20, 0, 0, 0, zone).toInstant().toEpochMilli()
        val earlierMs = ZonedDateTime.of(2026, 12, 9, 11, 0, 0, 0, zone).toInstant().toEpochMilli()

        val events = TimelineFeedBuilder.buildEvents(
            notes = listOf(
                Note(id = 1L, title = "Today Note", content = "", createdAtMillis = todayMs, updatedAtMillis = todayMs),
                Note(id = 2L, title = "Yesterday Note", content = "", createdAtMillis = yesterdayMs, updatedAtMillis = yesterdayMs),
                Note(id = 3L, title = "Earlier Note", content = "", createdAtMillis = earlierMs, updatedAtMillis = earlierMs)
            )
        )

        val sections = TimelineFeedBuilder.groupByDate(events, nowMillis = now, zoneId = zone)

        assertEquals(listOf("Today", "Yesterday", "Earlier"), sections.map { it.label })
        assertEquals("note_created_1", sections[0].events.single().id)
        assertEquals("note_created_2", sections[1].events.single().id)
        assertEquals("note_created_3", sections[2].events.single().id)
    }

    @Test
    fun `life manager modules map alongside knowledge hub events`() {
        val events = TimelineFeedBuilder.buildEvents(
            tasks = listOf(
                Task(
                    id = 1L,
                    title = "Ship Timeline",
                    priority = TaskPriority.HIGH,
                    isCompleted = true,
                    createdAtMillis = 1_000L,
                    updatedAtMillis = 9_000L
                )
            ),
            reminders = listOf(
                Reminder(id = 2L, title = "Standup", triggerAtMillis = 8_000L, createdAtMillis = 2_000L)
            ),
            habits = listOf(
                Habit(id = 3L, title = "Read", category = HabitCategory.LEARNING, createdAtMillis = 3_000L, updatedAtMillis = 3_000L)
            ),
            habitCompletions = listOf(
                HabitCompletion(id = 4L, habitId = 3L, epochDay = 20000L, completedCount = 1, targetCountSnapshot = 1, completedAtMillis = 7_000L)
            ),
            goals = listOf(
                GoalWithMilestones(
                    goal = Goal(
                        id = 5L,
                        title = "Master Kotlin",
                        category = GoalCategory.LEARNING,
                        status = GoalStatus.ACTIVE,
                        startEpochDay = 20000L,
                        createdAtMillis = 4_000L,
                        updatedAtMillis = 4_000L
                    ),
                    milestones = listOf(
                        GoalMilestone(id = 6L, goalId = 5L, title = "Coroutines", isCompleted = true, completedAtMillis = 8_500L)
                    )
                )
            ),
            calendarEvents = listOf(
                CalendarEvent(
                    id = 7L,
                    title = "Review",
                    startTimeMillis = 12_000L,
                    endTimeMillis = 13_000L,
                    category = CalendarEventCategory.WORK,
                    createdAtMillis = 5_000L,
                    updatedAtMillis = 5_000L
                )
            ),
            persistedEvents = listOf(
                TimelineItem(id = 8L, title = "System Ready", description = "Booted", category = TimelineCategory.SYSTEM, occurredAtMillis = 500L)
            )
        )

        assertEquals(9, events.size)
        assertEquals("task_completed_1", events.first().id)
        assertEquals("db_event_8", events.last().id)
        assertTrue(events.any { it.navigationTarget == TimelineNavigationTarget.Tasks })
        assertTrue(events.any { it.navigationTarget == TimelineNavigationTarget.Reminders })
        assertTrue(events.any { it.navigationTarget == TimelineNavigationTarget.Habits })
        assertTrue(events.any { it.navigationTarget == TimelineNavigationTarget.Goals })
        assertTrue(events.any { it.navigationTarget == TimelineNavigationTarget.Calendar(7L) })
    }

    private fun sampleDoc(
        id: Long,
        title: String,
        ext: String,
        mime: String,
        importedAt: Long,
        updatedAt: Long
    ): Document = Document(
        id = id,
        title = title,
        originalFileName = "$title.$ext",
        mimeType = mime,
        fileExtension = ext,
        category = DocumentCategory.WORK,
        fileSizeBytes = 1024L,
        sha256Hash = "hash_$id",
        localFilePath = "/data/user/0/com.prem.tejas/files/documents/$title.$ext",
        sourceDisplayName = "$title.$ext",
        importedAtMillis = importedAt,
        updatedAtMillis = updatedAt
    )
}

