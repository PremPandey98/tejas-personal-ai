package com.prem.tejas.domain.model

enum class TimelineCategory {
    SYSTEM,
    TASK,
    REMINDER,
    HABIT,
    GOAL,
    CALENDAR,
    NOTE,
    DOCUMENT,
    OCR,
    ASSISTANT,
    DEVICE,
    AUTOMATION
}

data class TimelineItem(
    val id: Long = 0L,
    val title: String,
    val description: String,
    val category: TimelineCategory = TimelineCategory.SYSTEM,
    val occurredAtMillis: Long
)

