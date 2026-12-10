package com.prem.tejas.data.repository

import com.prem.tejas.core.common.IoDispatcher
import com.prem.tejas.data.local.dao.TimelineDao
import com.prem.tejas.data.mapper.toDomain
import com.prem.tejas.data.mapper.toEntity
import com.prem.tejas.domain.model.TimelineItem
import com.prem.tejas.domain.repository.TimelineRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject

class TimelineRepositoryImpl @Inject constructor(
    private val timelineDao: TimelineDao,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : TimelineRepository {

    override fun observeTimelineEvents(): Flow<List<TimelineItem>> =
        timelineDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override suspend fun insertEvent(event: TimelineItem): Long = withContext(ioDispatcher) {
        timelineDao.insert(event.toEntity())
    }

    override suspend fun deleteEvent(id: Long) = withContext(ioDispatcher) {
        timelineDao.deleteById(id)
    }

    override suspend fun clearAllEvents() = withContext(ioDispatcher) {
        timelineDao.clearAll()
    }
}

