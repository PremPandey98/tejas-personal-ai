package com.prem.tejas.domain.repository

import com.prem.tejas.domain.model.NetworkSnapshot
import kotlinx.coroutines.flow.Flow

interface NetworkRepository {
    fun observeNetworkUpdates(): Flow<NetworkSnapshot>
    suspend fun getCurrentNetworkSnapshot(): NetworkSnapshot
}

