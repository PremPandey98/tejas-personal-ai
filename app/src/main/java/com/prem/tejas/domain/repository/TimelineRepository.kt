package com.prem.tejas.domain.repository

import com.prem.tejas.domain.model.TimelineItem
import kotlinx.coroutines.flow.Flow

interface TimelineRepository {
    fun observeTimelineEvents(): Flow<List<TimelineItem>>
    suspend fun insertEvent(event: TimelineItem): Long
    suspend fun deleteEvent(id: Long)
    suspend fun clearAllEvents()
}

