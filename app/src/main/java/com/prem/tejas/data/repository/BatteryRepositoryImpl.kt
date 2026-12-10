package com.prem.tejas.data.repository

import com.prem.tejas.core.common.IoDispatcher
import com.prem.tejas.data.battery.AndroidBatteryDataSource
import com.prem.tejas.domain.model.BatterySnapshot
import com.prem.tejas.domain.repository.BatteryRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import javax.inject.Inject

class BatteryRepositoryImpl @Inject constructor(
    private val dataSource: AndroidBatteryDataSource,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : BatteryRepository {

    override fun observeBatteryUpdates(): Flow<BatterySnapshot> =
        dataSource.observeBatteryChanges().flowOn(ioDispatcher)

    override suspend fun getCurrentBatterySnapshot(): BatterySnapshot = withContext(ioDispatcher) {
        dataSource.readSnapshot()
    }
}

