package com.prem.tejas.domain.repository

import com.prem.tejas.domain.model.HardwareSnapshot
import kotlinx.coroutines.flow.Flow

interface HardwareRepository {
    fun observeHardwareUpdates(): Flow<HardwareSnapshot>
    suspend fun getHardwareSnapshot(): HardwareSnapshot
}

