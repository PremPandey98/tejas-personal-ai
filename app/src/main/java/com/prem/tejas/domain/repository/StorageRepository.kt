package com.prem.tejas.domain.repository

import com.prem.tejas.domain.model.StorageSnapshot

interface StorageRepository {
    suspend fun getStorageSnapshot(): StorageSnapshot
}

