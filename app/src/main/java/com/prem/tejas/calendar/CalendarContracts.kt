package com.prem.tejas.calendar

import com.prem.tejas.domain.model.CalendarEvent

sealed interface CalendarScheduleResult {
    data class Exact(val scheduledAtMillis: Long) : CalendarScheduleResult
    data class InexactFallback(val scheduledAtMillis: Long) : CalendarScheduleResult
    data object Cancelled : CalendarScheduleResult
    data object SkippedPast : CalendarScheduleResult
}

interface CalendarScheduler {
    fun canScheduleExactAlarms(): Boolean
    fun schedule(
        event: CalendarEvent,
        nowMillis: Long = System.currentTimeMillis()
    ): CalendarScheduleResult
    fun cancel(eventId: Long)
}

interface CalendarNotifier {
    fun hasNotificationPermission(): Boolean
    fun showCalendarNotification(event: CalendarEvent): Boolean
    fun cancelNotification(eventId: Long)
}

