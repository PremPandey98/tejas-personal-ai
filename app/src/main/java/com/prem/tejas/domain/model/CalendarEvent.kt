package com.prem.tejas.domain.model

enum class CalendarEventCategory {
    PERSONAL,
    WORK,
    MEETING,
    OTHER
}

data class CalendarEvent(
    val id: Long = 0L,
    val title: String,
    val description: String = "",
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val isAllDay: Boolean = false,
    val category: CalendarEventCategory = CalendarEventCategory.PERSONAL,
    val location: String = "",
    val reminderEnabled: Boolean = false,
    val reminderMinutesBefore: Int = 10,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

