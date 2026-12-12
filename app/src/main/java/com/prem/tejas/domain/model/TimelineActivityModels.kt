package com.prem.tejas.domain.model

sealed interface TimelineNavigationTarget {
    data class NoteEditor(val noteId: Long) : TimelineNavigationTarget
    data class PdfDocument(val documentId: Long) : TimelineNavigationTarget
    data class TextDocument(val documentId: Long) : TimelineNavigationTarget
    data class ExternalDocument(val documentId: Long) : TimelineNavigationTarget
    data class OcrResult(val documentId: Long) : TimelineNavigationTarget
    data object Tasks : TimelineNavigationTarget
    data object Reminders : TimelineNavigationTarget
    data object Habits : TimelineNavigationTarget
    data object Goals : TimelineNavigationTarget
    data class Calendar(val eventId: Long) : TimelineNavigationTarget
}

data class TimelineActivityEvent(
    val id: String,
    val title: String,
    val description: String,
    val category: TimelineCategory,
    val occurredAtMillis: Long,
    val sourceId: Long? = null,
    val navigationTarget: TimelineNavigationTarget? = null
)

data class TimelineDateSection(
    val id: String,
    val label: String,
    val events: List<TimelineActivityEvent>
)

