package com.prem.tejas.domain.repository

import com.prem.tejas.domain.model.Task
import kotlinx.coroutines.flow.Flow

interface TaskRepository {
    fun observeTasks(): Flow<List<Task>>
    fun observePendingCount(): Flow<Int>
    suspend fun getTaskById(id: Long): Task?
    suspend fun upsertTask(task: Task): Long
    suspend fun setTaskCompleted(id: Long, completed: Boolean, updatedAtMillis: Long)
    suspend fun deleteTask(id: Long)
}

