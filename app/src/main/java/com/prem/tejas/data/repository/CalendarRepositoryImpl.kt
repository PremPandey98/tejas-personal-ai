package com.prem.tejas.data.repository

import com.prem.tejas.calendar.CalendarNotifier
import com.prem.tejas.calendar.CalendarScheduler
import com.prem.tejas.core.common.IoDispatcher
import com.prem.tejas.data.local.dao.CalendarEventDao
import com.prem.tejas.data.mapper.toDomain
import com.prem.tejas.data.mapper.toEntity
import com.prem.tejas.domain.model.CalendarEvent
import com.prem.tejas.domain.repository.CalendarRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject

class CalendarRepositoryImpl @Inject constructor(
    private val calendarEventDao: CalendarEventDao,
    private val calendarScheduler: CalendarScheduler,
    private val calendarNotifier: CalendarNotifier,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : CalendarRepository {

    override fun observeEventsInRange(
        rangeStartMillis: Long,
        rangeEndMillis: Long
    ): Flow<List<CalendarEvent>> {
        require(rangeEndMillis >= rangeStartMillis) {
            "rangeEndMillis ($rangeEndMillis) must be >= rangeStartMillis ($rangeStartMillis)"
        }
        return calendarEventDao.observeEventsInRange(
            rangeStartMillis = rangeStartMillis,
            rangeEndMillis = rangeEndMillis
        ).map { entities -> entities.map { it.toDomain() } }
    }

    override fun observeEventsForDate(
        dayStartMillis: Long,
        dayEndMillis: Long
    ): Flow<List<CalendarEvent>> {
        require(dayEndMillis >= dayStartMillis) {
            "dayEndMillis ($dayEndMillis) must be >= dayStartMillis ($dayStartMillis)"
        }
        return calendarEventDao.observeEventsForDate(
            dayStartMillis = dayStartMillis,
            dayEndMillis = dayEndMillis
        ).map { entities -> entities.map { it.toDomain() } }
    }

    override fun observeEventById(id: Long): Flow<CalendarEvent?> {
        require(id > 0L) { "Event id must be positive" }
        return calendarEventDao.observeById(id).map { it?.toDomain() }
    }

    override suspend fun getEventById(id: Long): CalendarEvent? = withContext(ioDispatcher) {
        require(id > 0L) { "Event id must be positive" }
        calendarEventDao.getById(id)?.toDomain()
    }

    override suspend fun getUpcomingNotificationEvents(
        nowMillis: Long
    ): List<CalendarEvent> = withContext(ioDispatcher) {
        calendarEventDao.getUpcomingNotificationEvents(nowMillis).map { it.toDomain() }
    }

    override suspend fun insertEvent(event: CalendarEvent): Long = withContext(ioDispatcher) {
        validateEvent(event)
        require(event.id >= 0L) { "Event id cannot be negative" }
        val generatedId = calendarEventDao.insert(event.toEntity())
        calendarScheduler.schedule(event.copy(id = generatedId))
        generatedId
    }

    override suspend fun updateEvent(event: CalendarEvent) = withContext(ioDispatcher) {
        require(event.id > 0L) { "Event id must be positive for update" }
        validateEvent(event)
        calendarEventDao.update(event.toEntity())
        calendarScheduler.schedule(event)
        if (!event.reminderEnabled) {
            calendarNotifier.cancelNotification(event.id)
        }
    }

    override suspend fun deleteEvent(event: CalendarEvent) = withContext(ioDispatcher) {
        require(event.id > 0L) { "Event id must be positive for delete" }
        calendarScheduler.cancel(event.id)
        calendarNotifier.cancelNotification(event.id)
        calendarEventDao.delete(event.toEntity())
    }

    override suspend fun deleteEventById(id: Long) = withContext(ioDispatcher) {
        require(id > 0L) { "Event id must be positive for delete" }
        calendarScheduler.cancel(id)
        calendarNotifier.cancelNotification(id)
        calendarEventDao.deleteById(id)
    }

    private fun validateEvent(event: CalendarEvent) {
        require(event.title.isNotBlank()) { "Event title cannot be blank" }
        require(event.endTimeMillis >= event.startTimeMillis) {
            "endTimeMillis (${event.endTimeMillis}) must be >= startTimeMillis (${event.startTimeMillis})"
        }
        require(event.reminderMinutesBefore >= 0) {
            "reminderMinutesBefore (${event.reminderMinutesBefore}) cannot be negative"
        }
    }
}

