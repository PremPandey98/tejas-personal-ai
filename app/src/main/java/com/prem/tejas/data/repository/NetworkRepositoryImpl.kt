package com.prem.tejas.data.repository

import com.prem.tejas.core.common.IoDispatcher
import com.prem.tejas.data.network.AndroidNetworkDataSource
import com.prem.tejas.domain.model.NetworkSnapshot
import com.prem.tejas.domain.repository.NetworkRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import javax.inject.Inject

class NetworkRepositoryImpl @Inject constructor(
    private val dataSource: AndroidNetworkDataSource,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : NetworkRepository {

    override fun observeNetworkUpdates(): Flow<NetworkSnapshot> =
        dataSource.observeNetworkChanges().flowOn(ioDispatcher)

    override suspend fun getCurrentNetworkSnapshot(): NetworkSnapshot = withContext(ioDispatcher) {
        dataSource.readSnapshot()
    }
}

