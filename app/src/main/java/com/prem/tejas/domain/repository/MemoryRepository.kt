package com.prem.tejas.domain.repository

import com.prem.tejas.domain.model.MemorySnapshot
import kotlinx.coroutines.flow.Flow

interface MemoryRepository {
    fun observeMemoryUpdates(intervalMillis: Long = 6_000L): Flow<MemorySnapshot>
    suspend fun getCurrentMemorySnapshot(): MemorySnapshot
}

