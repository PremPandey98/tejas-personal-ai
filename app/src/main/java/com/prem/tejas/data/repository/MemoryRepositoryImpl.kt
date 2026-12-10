package com.prem.tejas.data.repository

import com.prem.tejas.core.common.IoDispatcher
import com.prem.tejas.data.memory.AndroidMemoryDataSource
import com.prem.tejas.domain.model.MemorySnapshot
import com.prem.tejas.domain.repository.MemoryRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import javax.inject.Inject

class MemoryRepositoryImpl @Inject constructor(
    private val dataSource: AndroidMemoryDataSource,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : MemoryRepository {

    override fun observeMemoryUpdates(intervalMillis: Long): Flow<MemorySnapshot> = flow {
        val safeInterval = intervalMillis.coerceAtLeast(1_000L)
        while (currentCoroutineContext().isActive) {
            emit(dataSource.readSnapshot())
            delay(safeInterval)
        }
    }.flowOn(ioDispatcher)

    override suspend fun getCurrentMemorySnapshot(): MemorySnapshot = withContext(ioDispatcher) {
        dataSource.readSnapshot()
    }
}

