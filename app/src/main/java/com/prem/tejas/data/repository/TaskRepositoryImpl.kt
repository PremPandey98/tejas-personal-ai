package com.prem.tejas.data.repository

import com.prem.tejas.core.common.IoDispatcher
import com.prem.tejas.data.local.dao.TaskDao
import com.prem.tejas.data.mapper.toDomain
import com.prem.tejas.data.mapper.toEntity
import com.prem.tejas.domain.model.Task
import com.prem.tejas.domain.repository.TaskRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject

class TaskRepositoryImpl @Inject constructor(
    private val taskDao: TaskDao,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : TaskRepository {

    override fun observeTasks(): Flow<List<Task>> =
        taskDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override fun observePendingCount(): Flow<Int> =
        taskDao.observePendingCount()

    override suspend fun getTaskById(id: Long): Task? = withContext(ioDispatcher) {
        taskDao.getById(id)?.toDomain()
    }

    override suspend fun upsertTask(task: Task): Long = withContext(ioDispatcher) {
        taskDao.upsert(task.toEntity())
    }

    override suspend fun setTaskCompleted(
        id: Long,
        completed: Boolean,
        updatedAtMillis: Long
    ) = withContext(ioDispatcher) {
        taskDao.setCompleted(id = id, completed = completed, updatedAtMillis = updatedAtMillis)
    }

    override suspend fun deleteTask(id: Long) = withContext(ioDispatcher) {
        taskDao.deleteById(id)
    }
}

