package com.prem.tejas.domain.repository

import com.prem.tejas.domain.model.CalendarEvent
import kotlinx.coroutines.flow.Flow

interface CalendarRepository {
    fun observeEventsInRange(
        rangeStartMillis: Long,
        rangeEndMillis: Long
    ): Flow<List<CalendarEvent>>

    fun observeEventsForDate(
        dayStartMillis: Long,
        dayEndMillis: Long
    ): Flow<List<CalendarEvent>>

    fun observeEventById(id: Long): Flow<CalendarEvent?>

    suspend fun getEventById(id: Long): CalendarEvent?

    suspend fun getUpcomingNotificationEvents(nowMillis: Long): List<CalendarEvent>

    suspend fun insertEvent(event: CalendarEvent): Long

    suspend fun updateEvent(event: CalendarEvent)

    suspend fun deleteEvent(event: CalendarEvent)

    suspend fun deleteEventById(id: Long)
}

