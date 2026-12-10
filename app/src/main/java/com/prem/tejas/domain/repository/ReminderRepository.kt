package com.prem.tejas.domain.repository

import com.prem.tejas.domain.model.Reminder
import kotlinx.coroutines.flow.Flow

interface ReminderRepository {
    fun observeReminders(): Flow<List<Reminder>>
    fun observeUpcomingCount(): Flow<Int>
    suspend fun getPendingReminders(): List<Reminder>
    suspend fun getReminderById(id: Long): Reminder?
    suspend fun upsertReminder(reminder: Reminder): Long
    suspend fun setReminderCompleted(id: Long, completed: Boolean)
    suspend fun deleteReminder(id: Long)
}

