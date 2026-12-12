package com.prem.tejas.domain.repository

import com.prem.tejas.domain.model.KnowledgeSearchFilter
import com.prem.tejas.domain.model.KnowledgeSearchOverview
import com.prem.tejas.domain.model.KnowledgeSearchResponse
import kotlinx.coroutines.flow.Flow

interface KnowledgeSearchRepository {
    suspend fun search(
        query: String,
        sourceFilter: KnowledgeSearchFilter = KnowledgeSearchFilter.ALL
    ): KnowledgeSearchResponse

    fun observeOverview(): Flow<KnowledgeSearchOverview>
}

