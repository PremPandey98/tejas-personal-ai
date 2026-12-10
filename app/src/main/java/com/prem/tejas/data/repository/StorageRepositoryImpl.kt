package com.prem.tejas.data.repository

import com.prem.tejas.core.common.IoDispatcher
import com.prem.tejas.data.storage.AndroidStorageDataSource
import com.prem.tejas.domain.model.StorageSnapshot
import com.prem.tejas.domain.repository.StorageRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject

class StorageRepositoryImpl @Inject constructor(
    private val dataSource: AndroidStorageDataSource,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : StorageRepository {

    override suspend fun getStorageSnapshot(): StorageSnapshot = withContext(ioDispatcher) {
        dataSource.readSnapshot()
    }
}

