package com.prem.tejas.domain.repository

import com.prem.tejas.domain.model.BatterySnapshot
import kotlinx.coroutines.flow.Flow

interface BatteryRepository {
    fun observeBatteryUpdates(): Flow<BatterySnapshot>
    suspend fun getCurrentBatterySnapshot(): BatterySnapshot
}

