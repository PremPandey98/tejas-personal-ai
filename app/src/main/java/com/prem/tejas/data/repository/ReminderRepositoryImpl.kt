package com.prem.tejas.data.repository

import com.prem.tejas.core.common.IoDispatcher
import com.prem.tejas.data.local.dao.ReminderDao
import com.prem.tejas.data.mapper.toDomain
import com.prem.tejas.data.mapper.toEntity
import com.prem.tejas.domain.model.Reminder
import com.prem.tejas.domain.repository.ReminderRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject

class ReminderRepositoryImpl @Inject constructor(
    private val reminderDao: ReminderDao,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : ReminderRepository {

    override fun observeReminders(): Flow<List<Reminder>> =
        reminderDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override fun observeUpcomingCount(): Flow<Int> =
        reminderDao.observeUpcomingCount()

    override suspend fun getPendingReminders(): List<Reminder> = withContext(ioDispatcher) {
        reminderDao.getPendingReminders().map { it.toDomain() }
    }

    override suspend fun getReminderById(id: Long): Reminder? = withContext(ioDispatcher) {
        reminderDao.getById(id)?.toDomain()
    }

    override suspend fun upsertReminder(reminder: Reminder): Long = withContext(ioDispatcher) {
        reminderDao.upsert(reminder.toEntity())
    }

    override suspend fun setReminderCompleted(
        id: Long,
        completed: Boolean
    ) = withContext(ioDispatcher) {
        reminderDao.setCompleted(id = id, completed = completed)
    }

    override suspend fun deleteReminder(id: Long) = withContext(ioDispatcher) {
        reminderDao.deleteById(id)
    }
}

