package com.prem.tejas.data.repository

import com.prem.tejas.core.common.IoDispatcher
import com.prem.tejas.data.hardware.AndroidHardwareDataSource
import com.prem.tejas.domain.model.HardwareSnapshot
import com.prem.tejas.domain.repository.HardwareRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import javax.inject.Inject

class HardwareRepositoryImpl @Inject constructor(
    private val dataSource: AndroidHardwareDataSource,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : HardwareRepository {

    override fun observeHardwareUpdates(): Flow<HardwareSnapshot> =
        dataSource.observeHardwareChanges().flowOn(ioDispatcher)

    override suspend fun getHardwareSnapshot(): HardwareSnapshot = withContext(ioDispatcher) {
        dataSource.readSnapshot()
    }
}

