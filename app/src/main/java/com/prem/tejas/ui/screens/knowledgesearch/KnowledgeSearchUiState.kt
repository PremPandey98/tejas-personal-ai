package com.prem.tejas.ui.screens.knowledgesearch

import com.prem.tejas.domain.model.KnowledgeSearchFilter
import com.prem.tejas.domain.model.KnowledgeSearchOverview
import com.prem.tejas.domain.model.KnowledgeSearchResult
import com.prem.tejas.domain.model.KnowledgeSearchSource

data class KnowledgeSearchUiState(
    val query: String = "",
    val selectedFilter: KnowledgeSearchFilter = KnowledgeSearchFilter.ALL,
    val isSearching: Boolean = false,
    val hasSearched: Boolean = false,
    val results: List<KnowledgeSearchResult> = emptyList(),
    val totalCount: Int = 0,
    val countBySource: Map<KnowledgeSearchSource, Int> = emptyMap(),
    val overview: KnowledgeSearchOverview = KnowledgeSearchOverview(),
    val errorMessage: String? = null
)

